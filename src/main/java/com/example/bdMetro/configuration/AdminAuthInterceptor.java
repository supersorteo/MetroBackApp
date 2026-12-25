package com.example.bdMetro.configuration;

import com.example.bdMetro.util.CountryCatalog;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.http.server.PathContainer;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.ServletRequestPathUtils;
import org.springframework.web.util.UrlPathHelper;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Component
public class AdminAuthInterceptor implements HandlerInterceptor {

    public static final String CLAIMS_ATTR = "adminClaims";

    private record Rule(Set<String> methods, String pattern) {
        boolean matches(String method, String path, AntPathMatcher matcher) {
            return (methods.isEmpty() || methods.contains(method)) && matcher.match(pattern, path);
        }
    }

    private static Rule any(String pattern) { return new Rule(Set.of(), pattern); }
    private static Rule on(String pattern, String... methods) { return new Rule(Set.of(methods), pattern); }

    private static final List<Rule> ADMIN_RULES = List.of(
        on("/admin-panel", "GET"),
        on("/admin-panel/*", "GET", "PUT", "DELETE"),
        on("/admin-panel/pais/*", "GET"),
        on("/admin-panel/*/limits", "PUT"),
        on("/admin-panel/*/mensaje", "PUT"),
        on("/admin-panel/*/pdf-mensual", "PUT", "DELETE"),
        any("/admin-panel/verificaciones"),
        any("/admin-panel/verificaciones-pendientes"),
        any("/admin-panel/verificaciones/**"),

        on("/auth/codes/pais/*", "GET"),
        on("/auth/agg-code", "POST"),
        on("/auth/agg-codes", "POST"),
        on("/auth/codes/*", "PUT", "DELETE"),
        on("/auth/codes/*/full", "DELETE"),
        on("/auth/codes/*/summary", "GET"),
        on("/auth/codes/*/expiry", "PATCH"),
        on("/auth/codes/*/max-devices", "PATCH"),
        on("/auth/codes/*/disable", "PATCH"),
        on("/auth/codes/*/enable", "PATCH"),
        on("/auth/codes/*/sessions", "GET", "DELETE"),
        on("/auth/sessions/summary", "GET"),
        any("/auth/admin/**"),

        any("/api/admin/legacy-codes"),
        any("/api/admin/legacy-codes/**"),

        on("/api/ajuste-precio-admin", "POST"),
        on("/api/ajuste-precio-material-admin", "POST"),
        on("/api/tareas", "POST"),
        on("/api/tareas/*", "PUT", "DELETE"),
        on("/api/provincias", "POST"),
        on("/api/provincias/*", "PUT", "DELETE"),
        any("/api/precios-materiales/admin"),
        any("/api/precios-materiales/admin/**")
    );

    private static final Rule SSE_RULE = on("/auth/admin/events", "GET");
    private static final Rule OWNER_RULE = any("/owner/**");
    private static final Rule OWNER_PUBLIC_RULE = on("/owner/login", "POST");

    private static final Logger log = LoggerFactory.getLogger(AdminAuthInterceptor.class);

    private final AntPathMatcher matcher = new AntPathMatcher();
    private final AdminTokenService tokenService;
    private final ObjectMapper objectMapper;
    private final String mode;

    public AdminAuthInterceptor(AdminTokenService tokenService,
                                ObjectMapper objectMapper,
                                @Value("${admin.auth.mode:enforce}") String mode) {
        this.tokenService = tokenService;
        this.objectMapper = objectMapper;
        this.mode = mode == null ? "enforce" : mode.trim().toLowerCase();
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("OPTIONS".equals(request.getMethod())) return true;
        // El redespacho async (cierre del stream SSE) ya fue controlado; la respuesta está abierta y no admite otro rechazo
        if (request.getDispatcherType() == DispatcherType.ASYNC) return true;

        String method = request.getMethod();
        final String path = normalizedPath(request);

        boolean ownerRoute = OWNER_RULE.matches(method, path, matcher) && !OWNER_PUBLIC_RULE.matches(method, path, matcher);
        boolean adminRoute = ownerRoute || ADMIN_RULES.stream().anyMatch(r -> r.matches(method, path, matcher));
        if (!adminRoute || ("off".equals(mode) && !ownerRoute)) return true;

        // EventSource no permite cabeceras: el stream solo acepta un pase SSE de corta vida por query
        boolean stream = SSE_RULE.matches(method, path, matcher);
        Optional<AdminTokenService.Claims> claims =
                tokenService.verify(stream ? request.getParameter("ticket") : extractToken(request));
        boolean allowed = claims.isPresent() && (stream
                ? AdminTokenService.ROLE_SSE.equals(claims.get().role())
                : isAuthorized(claims.get(), ownerRoute, method, path));

        if (allowed) {
            request.setAttribute(CLAIMS_ATTR, claims.get());
            return true;
        }

        if ("observe".equals(mode) && !ownerRoute) {
            log.warn("[ADMIN-AUTH][observe] sin credencial válida: {} {}", method, path);
            return true;
        }

        log.warn("[ADMIN-AUTH] rechazado: {} {}", method, path);
        int status = claims.isPresent() ? 403 : 401;
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(
                Map.of("error", status == 401 ? "Autenticación de administrador requerida" : "No autorizado para este recurso")));
        return false;
    }

    // Debe coincidir con la ruta que Spring usa para elegir el handler: decodificada y sin ;params ni segmentos vacíos
    private String normalizedPath(HttpServletRequest request) {
        if (ServletRequestPathUtils.hasParsedRequestPath(request)) {
            StringBuilder sb = new StringBuilder();
            for (PathContainer.Element element : ServletRequestPathUtils.getParsedRequestPath(request).pathWithinApplication().elements()) {
                if (element instanceof PathContainer.PathSegment segment && !segment.valueToMatch().isEmpty()) {
                    sb.append('/').append(segment.valueToMatch());
                }
            }
            return sb.length() == 0 ? "/" : sb.toString();
        }
        String lookup = UrlPathHelper.defaultInstance.getLookupPathForRequest(request);
        lookup = lookup.replaceAll("/{2,}", "/");
        return lookup.length() > 1 && lookup.endsWith("/") ? lookup.substring(0, lookup.length() - 1) : lookup;
    }

    private boolean isAuthorized(AdminTokenService.Claims claims, boolean ownerRoute, String method, String path) {
        if (AdminTokenService.ROLE_OWNER.equals(claims.role())) return true;
        if (ownerRoute || !AdminTokenService.ROLE_ADMIN.equals(claims.role())) return false;

        if (path.equals("/admin-panel")) return false;
        if (path.startsWith("/admin-panel/") && "DELETE".equals(method) && path.split("/").length == 3) return false;

        String[] seg = path.split("/");
        if (path.startsWith("/admin-panel/") && seg.length >= 3 && !isReservedAdminPanelSegment(seg[2])) {
            return claims.subject().equals(seg[2]);
        }
        if (path.startsWith("/auth/codes/pais/") && seg.length >= 5) {
            return CountryCatalog.normalizeCode(seg[4]).equals(CountryCatalog.normalizeCode(claims.pais()));
        }
        if (path.startsWith("/admin-panel/pais/") && seg.length >= 4) {
            return CountryCatalog.normalizeCode(seg[3]).equals(CountryCatalog.normalizeCode(claims.pais()));
        }
        return true;
    }

    private boolean isReservedAdminPanelSegment(String segment) {
        return Set.of("pais", "verificaciones", "verificaciones-pendientes", "limits", "fx-rate", "login").contains(segment);
    }

    private String extractToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return header.substring(7).trim();
        }
        return null;
    }
}
