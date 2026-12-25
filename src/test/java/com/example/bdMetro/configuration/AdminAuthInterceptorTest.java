package com.example.bdMetro.configuration;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

class AdminAuthInterceptorTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef-test";

    private final AdminTokenService tokens = new AdminTokenService(SECRET);

    private AdminAuthInterceptor interceptor(String mode) {
        return new AdminAuthInterceptor(tokens, new ObjectMapper(), mode);
    }

    private int call(AdminAuthInterceptor i, String method, String uri, String token) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest(method, uri);
        if (token != null) req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse res = new MockHttpServletResponse();
        boolean ok = i.preHandle(req, res, new Object());
        return ok ? 200 : res.getStatus();
    }

    @Test
    void publicEndpointsStayOpen() throws Exception {
        AdminAuthInterceptor i = interceptor("enforce");
        assertEquals(200, call(i, "POST", "/admin-panel/login", null));
        assertEquals(200, call(i, "GET", "/admin-panel/limits/pais/AR", null));
        assertEquals(200, call(i, "GET", "/admin-panel/pais/AR/mensaje", null));
        assertEquals(200, call(i, "GET", "/admin-panel/fx-rate/ARS", null));
        assertEquals(200, call(i, "POST", "/auth/login", null));
        assertEquals(200, call(i, "POST", "/auth/recover-code", null));
        assertEquals(200, call(i, "GET", "/admin-panel/pais/ar/pdf-mensual", null));
        assertEquals(200, call(i, "GET", "/admin-panel/pais/ar/pdf-mensual/archivo", null));
        assertEquals(200, call(i, "POST", "/auth/codes", null));
        assertEquals(200, call(i, "GET", "/auth/codes/ABC123", null));
        assertEquals(200, call(i, "GET", "/auth/codes/ABC123/status", null));
        assertEquals(200, call(i, "GET", "/api/tareas/by-pais", null));
        assertEquals(200, call(i, "GET", "/api/precios-materiales", null));
        assertEquals(200, call(i, "GET", "/api/ajuste-precio-admin/AR", null));
        assertEquals(200, call(i, "POST", "/api/payments/verificacion/checkout", null));
        assertEquals(200, call(i, "GET", "/api/legacy-codes/check/X", null));
        assertEquals(200, call(i, "POST", "/owner/login", null));
        assertEquals(200, call(i, "OPTIONS", "/admin-panel/verificaciones", null));
    }

    @Test
    void adminEndpointsRequireToken() throws Exception {
        AdminAuthInterceptor i = interceptor("enforce");
        assertEquals(401, call(i, "GET", "/admin-panel/verificaciones", null));
        assertEquals(401, call(i, "POST", "/admin-panel/verificaciones/5/activar", null));
        assertEquals(401, call(i, "PUT", "/admin-panel/ar", null));
        assertEquals(401, call(i, "PUT", "/admin-panel/ar/limits", null));
        assertEquals(401, call(i, "GET", "/admin-panel", null));
        assertEquals(401, call(i, "POST", "/auth/agg-code", null));
        assertEquals(401, call(i, "DELETE", "/auth/codes/ABC", null));
        assertEquals(401, call(i, "PUT", "/auth/codes/ABC", null));
        assertEquals(401, call(i, "PATCH", "/auth/codes/ABC/expiry", null));
        assertEquals(401, call(i, "GET", "/auth/codes/pais/AR", null));
        assertEquals(401, call(i, "GET", "/auth/admin/events", null));
        assertEquals(401, call(i, "POST", "/auth/admin/codes/A/force-migrate-to/B", null));
        assertEquals(401, call(i, "GET", "/api/admin/legacy-codes", null));
        assertEquals(401, call(i, "POST", "/api/tareas", null));
        assertEquals(401, call(i, "DELETE", "/api/tareas/3", null));
        assertEquals(401, call(i, "GET", "/api/precios-materiales/admin", null));
        assertEquals(401, call(i, "POST", "/api/ajuste-precio-admin", null));
        assertEquals(401, call(i, "GET", "/owner/admins", null));
        assertEquals(401, call(i, "PUT", "/admin-panel/ar/pdf-mensual", null));
        assertEquals(401, call(i, "DELETE", "/admin-panel/ar/pdf-mensual", null));
    }

    @Test
    void invalidAndExpiredTokensAreRejected() throws Exception {
        AdminAuthInterceptor i = interceptor("enforce");
        String good = tokens.issue("ar", AdminTokenService.ROLE_ADMIN, "AR", 10);
        assertEquals(200, call(i, "GET", "/admin-panel/verificaciones", good));
        assertEquals(401, call(i, "GET", "/admin-panel/verificaciones", good + "x"));
        assertEquals(401, call(i, "GET", "/admin-panel/verificaciones", "basura"));
        String expired = tokens.issue("ar", AdminTokenService.ROLE_ADMIN, "AR", -1);
        assertEquals(401, call(i, "GET", "/admin-panel/verificaciones", expired));
        String forged = new AdminTokenService("otro-secreto-distinto-de-32-caracteres-xx").issue("ar", AdminTokenService.ROLE_ADMIN, "AR", 10);
        assertEquals(401, call(i, "GET", "/admin-panel/verificaciones", forged));
    }

    @Test
    void adminIsScopedToOwnCountry() throws Exception {
        AdminAuthInterceptor i = interceptor("enforce");
        String ar = tokens.issue("ar", AdminTokenService.ROLE_ADMIN, "AR", 10);
        assertEquals(200, call(i, "PUT", "/admin-panel/ar", ar));
        assertEquals(200, call(i, "PUT", "/admin-panel/ar/limits", ar));
        assertEquals(403, call(i, "PUT", "/admin-panel/uy", ar));
        assertEquals(403, call(i, "PUT", "/admin-panel/uy/mensaje", ar));
        assertEquals(200, call(i, "PUT", "/admin-panel/ar/pdf-mensual", ar));
        assertEquals(403, call(i, "PUT", "/admin-panel/uy/pdf-mensual", ar));
        assertEquals(403, call(i, "DELETE", "/admin-panel/uy/pdf-mensual", ar));
        assertEquals(200, call(i, "GET", "/auth/codes/pais/AR", ar));
        assertEquals(403, call(i, "GET", "/auth/codes/pais/UY", ar));
        assertEquals(403, call(i, "GET", "/admin-panel", ar));
        assertEquals(403, call(i, "DELETE", "/admin-panel/ar", ar));
        assertEquals(403, call(i, "GET", "/owner/admins", ar));
    }

    @Test
    void ownerPassesEverywhere() throws Exception {
        AdminAuthInterceptor i = interceptor("enforce");
        String owner = tokens.issue("owner", AdminTokenService.ROLE_OWNER, "", 10);
        assertEquals(200, call(i, "GET", "/owner/admins", owner));
        assertEquals(200, call(i, "POST", "/owner/admins/ar/reset-password", owner));
        assertEquals(200, call(i, "PUT", "/admin-panel/uy", owner));
        assertEquals(200, call(i, "GET", "/admin-panel", owner));
    }

    @Test
    void sseAcceptsOnlyAShortTicketInQuery() throws Exception {
        AdminAuthInterceptor i = interceptor("enforce");
        String ticket = tokens.issue("ar", AdminTokenService.ROLE_SSE, "AR", 1);
        assertEquals(200, stream(i, "ticket", ticket));
        String session = tokens.issue("ar", AdminTokenService.ROLE_ADMIN, "AR", 10);
        assertEquals(401, stream(i, "token", session));
        assertEquals(403, stream(i, "ticket", session));

        assertEquals(403, call(i, "GET", "/admin-panel/verificaciones", ticket));
        assertEquals(403, call(i, "POST", "/auth/admin/events/ticket", ticket));
        assertEquals(200, call(i, "POST", "/auth/admin/events/ticket", session));
    }

    @Test
    void asyncRedispatchOfAnOpenStreamIsNotCheckedAgain() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/auth/admin/events");
        req.setDispatcherType(jakarta.servlet.DispatcherType.ASYNC);
        req.setParameter("ticket", tokens.issue("ar", AdminTokenService.ROLE_SSE, "AR", -1));
        assertTrue(interceptor("enforce").preHandle(req, new MockHttpServletResponse(), new Object()));
    }

    private int stream(AdminAuthInterceptor i, String param, String value) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/auth/admin/events");
        req.setParameter(param, value);
        MockHttpServletResponse res = new MockHttpServletResponse();
        return i.preHandle(req, res, new Object()) ? 200 : res.getStatus();
    }

    @Test
    void observeAndOffModesNeverBlock() throws Exception {
        assertEquals(200, call(interceptor("observe"), "DELETE", "/auth/codes/ABC", null));
        assertEquals(200, call(interceptor("off"), "DELETE", "/auth/codes/ABC", null));
    }

    @Test
    void ownerRoutesStayProtectedInEveryMode() throws Exception {
        for (String mode : new String[] {"observe", "off"}) {
            assertEquals(401, call(interceptor(mode), "GET", "/owner/admins", null));
            assertEquals(401, call(interceptor(mode), "PUT", "/owner/account", null));
            assertEquals(401, call(interceptor(mode), "POST", "/owner/admins/ar/reset-password", null));
            assertEquals(200, call(interceptor(mode), "POST", "/owner/login", null));
        }
    }

    @Test
    void obfuscatedPathsCannotBypassProtection() throws Exception {
        AdminAuthInterceptor i = interceptor("enforce");
        assertEquals(401, call(i, "GET", "/admin-panel;x=1/verificaciones", null));
        assertEquals(401, call(i, "GET", "/admin-panel/verificaciones;jsessionid=1", null));
        assertEquals(401, call(i, "GET", "/%61dmin-panel/verificaciones", null));
        assertEquals(401, call(i, "GET", "/admin-panel/%76erificaciones", null));
        assertEquals(401, call(i, "GET", "//admin-panel//verificaciones", null));
        assertEquals(401, call(i, "GET", "/admin-panel/verificaciones/", null));
        assertEquals(401, call(i, "DELETE", "/auth;a=b/codes/ABC", null));
        assertEquals(401, call(i, "DELETE", "/auth/codes/%41BC", null));
        assertEquals(401, call(i, "GET", "/owner;x/admins", null));
        assertEquals(401, call(i, "GET", "/%6Fwner/admins", null));
    }
}
