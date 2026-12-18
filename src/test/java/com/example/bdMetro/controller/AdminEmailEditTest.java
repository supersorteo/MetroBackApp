package com.example.bdMetro.controller;

import com.example.bdMetro.configuration.AdminTokenService;
import com.example.bdMetro.entity.AccessCode;
import com.example.bdMetro.services.AuthenticationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminEmailEditTest {

    private final AuthenticationService service = mock(AuthenticationService.class);
    private final AuthenticationController controller = new AuthenticationController();

    @BeforeEach
    void setUp() {
        AccessCode user = new AccessCode();
        user.setCode("ABC123");
        user.setPais("Argentina");
        when(service.getCode(anyString())).thenReturn(user);
        when(service.updateCode(anyString(), any(), any(), any(), any(), any())).thenReturn(user);
        ReflectionTestUtils.setField(controller, "authenticationService", service);
    }

    private int edit(String role, String pais, Map<String, String> body) {
        AdminTokenService.Claims claims = new AdminTokenService.Claims("x", role, pais, Long.MAX_VALUE);
        return controller.updateCode("ABC123", body, claims).getStatusCode().value();
    }

    @Test
    void adminEditsOnlyUsersOfItsCountry() {
        Map<String, String> email = Map.of("email", "a@b.com");
        assertEquals(200, edit(AdminTokenService.ROLE_ADMIN, "AR", email));
        assertEquals(403, edit(AdminTokenService.ROLE_ADMIN, "UY", email));
        assertEquals(403, edit(AdminTokenService.ROLE_ADMIN, "AR", Map.of("pais", "Uruguay")));
        assertEquals(200, edit(AdminTokenService.ROLE_OWNER, "", email));
    }
}
