package com.example.bdMetro.controller;

import com.example.bdMetro.configuration.LoginRateLimitInterceptor;
import com.example.bdMetro.entity.AccessCode;
import com.example.bdMetro.repository.AccessCodeRepository;
import com.example.bdMetro.services.AuthenticationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RecoverCodeTest {

    private final AccessCodeRepository repo = mock(AccessCodeRepository.class);
    private final AuthenticationService service = new AuthenticationService();
    private final AuthenticationController controller = new AuthenticationController();
    private AccessCode user;

    @BeforeEach
    void setUp() {
        user = new AccessCode();
        user.setCode("ABC123");
        user.setEmail("juan@mail.com");
        when(repo.findByEmail("juan@mail.com")).thenReturn(user);
        ReflectionTestUtils.setField(service, "accessCodeRepository", repo);
        ReflectionTestUtils.setField(controller, "authenticationService", service);
    }

    private ResponseEntity<?> recover(String email) {
        Map<String, String> body = new HashMap<>();
        body.put("email", email);
        return controller.recoverCode(body);
    }

    @Test
    void foundIgnoresCaseAndSpaces() {
        ResponseEntity<?> r = recover("  Juan@Mail.COM ");
        assertEquals(200, r.getStatusCode().value());
        Map<?, ?> b = (Map<?, ?>) r.getBody();
        assertEquals("ABC123", b.get("code"));
        assertEquals(false, b.get("vencido"));
    }

    @Test
    void expiredIsFlagged() {
        user.setFechaVencimiento(LocalDate.now().minusDays(1));
        assertEquals(true, ((Map<?, ?>) recover("juan@mail.com").getBody()).get("vencido"));
    }

    @Test
    void disabledIs403() {
        user.setDisabled(true);
        assertEquals(403, recover("juan@mail.com").getStatusCode().value());
    }

    @Test
    void unknownBlankNullAndMalformedAre404() {
        assertEquals(404, recover("otro@mail.com").getStatusCode().value());
        assertEquals(404, recover("").getStatusCode().value());
        assertEquals(404, recover(null).getStatusCode().value());
        assertEquals(404, recover("no-es-correo").getStatusCode().value());
    }

    @Test
    void rateLimitReturns429AfterEightPosts() throws Exception {
        LoginRateLimitInterceptor in = new LoginRateLimitInterceptor();
        int last = 200;
        for (int i = 0; i < 9; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/auth/recover-code");
            req.addHeader("X-Forwarded-For", "9.9.9.9");
            MockHttpServletResponse res = new MockHttpServletResponse();
            if (!in.preHandle(req, res, new Object())) last = res.getStatus();
        }
        assertEquals(429, last);
    }
}
