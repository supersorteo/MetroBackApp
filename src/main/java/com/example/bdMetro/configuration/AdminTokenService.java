package com.example.bdMetro.configuration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;

@Component
public class AdminTokenService {

    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_OWNER = "OWNER";
    public static final String ROLE_SSE = "SSE";

    public record Claims(String subject, String role, String pais, long expiresAtEpochSec) {}

    private static final Logger log = LoggerFactory.getLogger(AdminTokenService.class);
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64D = Base64.getUrlDecoder();

    private final byte[] secret;

    public AdminTokenService(@Value("${admin.token.secret:}") String configuredSecret) {
        if (configuredSecret == null || configuredSecret.length() < 32) {
            byte[] random = new byte[48];
            new SecureRandom().nextBytes(random);
            this.secret = random;
            log.warn("[ADMIN-AUTH] ADMIN_TOKEN_SECRET ausente o menor a 32 caracteres: se usa un secreto temporal, las sesiones admin se pierden al reiniciar.");
        } else {
            this.secret = configuredSecret.getBytes(StandardCharsets.UTF_8);
        }
    }

    public String issue(String subject, String role, String pais, long ttlMinutes) {
        long exp = System.currentTimeMillis() / 1000 + ttlMinutes * 60;
        String payload = subject + "|" + role + "|" + (pais == null ? "" : pais) + "|" + exp;
        String body = B64.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return body + "." + B64.encodeToString(sign(body));
    }

    public Optional<Claims> verify(String token) {
        if (token == null || token.isBlank()) return Optional.empty();
        int dot = token.indexOf('.');
        if (dot <= 0 || dot == token.length() - 1) return Optional.empty();
        String body = token.substring(0, dot);
        try {
            byte[] given = B64D.decode(token.substring(dot + 1));
            if (!MessageDigest.isEqual(sign(body), given)) return Optional.empty();
            String[] parts = new String(B64D.decode(body), StandardCharsets.UTF_8).split("\\|", -1);
            if (parts.length != 4) return Optional.empty();
            long exp = Long.parseLong(parts[3]);
            if (exp <= System.currentTimeMillis() / 1000) return Optional.empty();
            return Optional.of(new Claims(parts[0], parts[1], parts[2], exp));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private byte[] sign(String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(body.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo firmar el token", e);
        }
    }
}
