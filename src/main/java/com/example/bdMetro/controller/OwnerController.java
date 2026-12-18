package com.example.bdMetro.controller;

import com.example.bdMetro.configuration.AdminTokenService;
import com.example.bdMetro.entity.AdminPanel;
import com.example.bdMetro.services.AdminPanelService;
import com.example.bdMetro.services.OwnerAccountService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/owner")
public class OwnerController {

    @Autowired
    private AdminPanelService adminPanelService;

    @Autowired
    private AdminTokenService tokenService;

    @Autowired
    private OwnerAccountService accountService;

    @Value("${owner.token.ttl-minutes:120}")
    private long ttlMinutes;

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> body) {
        if (!accountService.isConfigured()) {
            return ResponseEntity.status(503).body(Map.of("error", "Acceso de propietario no configurado"));
        }
        if (!accountService.matches(body.get("username"), body.get("password"))) {
            return ResponseEntity.status(401).body(Map.of("error", "Credenciales incorrectas"));
        }
        String token = tokenService.issue("owner", AdminTokenService.ROLE_OWNER, "", ttlMinutes);
        return ResponseEntity.ok(Map.of("token", token, "expiresInMinutes", ttlMinutes));
    }

    @GetMapping("/account")
    public Map<String, String> account() {
        return Map.of("username", accountService.username());
    }

    @PutMapping("/account")
    public ResponseEntity<?> updateAccount(@RequestBody Map<String, String> body) {
        try {
            accountService.update(body.get("currentPassword"), body.get("username"), body.get("newPassword"));
            return ResponseEntity.ok(Map.of("username", accountService.username()));
        } catch (OwnerAccountService.WrongPasswordException e) {
            // 403 y no 401: el front interpreta 401 como sesión vencida.
            return ResponseEntity.status(403).body(Map.of("error", "La contraseña actual no es correcta"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/admins")
    public List<Map<String, String>> admins() {
        return adminPanelService.getAll().stream()
                .map(a -> Map.of("id", a.getId(), "pais", a.getPais(), "nombre", a.getNombre(), "username", a.getUsername()))
                .toList();
    }

    @PostMapping("/admins/{id}/reset-password")
    public ResponseEntity<?> resetPassword(@PathVariable String id) {
        try {
            String temp = adminPanelService.resetPassword(id);
            return ResponseEntity.ok(Map.of("id", id, "temporaryPassword", temp));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        }
    }
}
