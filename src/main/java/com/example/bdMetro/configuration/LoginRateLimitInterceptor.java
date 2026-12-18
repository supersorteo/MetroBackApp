package com.example.bdMetro.configuration;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Component
public class LoginRateLimitInterceptor implements HandlerInterceptor {

    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .expireAfterAccess(1, TimeUnit.HOURS)
            .maximumSize(10_000)
            .build();

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        if (!"POST".equals(req.getMethod())) return true;
        Bucket bucket = buckets.get(clientIp(req), k -> Bucket.builder()
                .addLimit(Bandwidth.simple(8, Duration.ofMinutes(10)))
                .build());
        if (bucket.tryConsume(1)) return true;

        res.setStatus(429);
        res.setContentType("application/json;charset=UTF-8");
        res.getWriter().write("{\"error\":\"Demasiados intentos. Intentá nuevamente en unos minutos.\"}");
        return false;
    }

    // Detrás del proxy de Railway remoteAddr es siempre el proxy; el último valor de X-Forwarded-For lo agrega el proxy y no es falsificable por el cliente
    private String clientIp(HttpServletRequest req) {
        String xff = req.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            String[] parts = xff.split(",");
            return parts[parts.length - 1].trim();
        }
        return req.getRemoteAddr();
    }
}
