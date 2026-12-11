package com.example.bdMetro.controller;

import com.example.bdMetro.dto.AdminMembershipLimitsDto;
import com.example.bdMetro.dto.EmpresaVerificacionAdminDto;
import com.example.bdMetro.entity.AdminPanel;
import com.example.bdMetro.payments.service.FxRateService;
import com.example.bdMetro.services.AdminPanelService;
import com.example.bdMetro.services.AdminSseService;
import com.example.bdMetro.services.EmpresaVerificacionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/admin-panel")
public class AdminPanelController {

    @Autowired
    private AdminPanelService adminPanelService;

    @Autowired
    private AdminSseService adminSseService;

    @Autowired
    private FxRateService fxRateService;

    @Autowired
    private EmpresaVerificacionService verificacionService;

    /** GET /admin-panel — todos los admins */
    @GetMapping
    public List<AdminPanel> getAll() {
        return adminPanelService.getAll();
    }

    /** GET /admin-panel/{id} — por id (ar, uy, co) */
    @GetMapping("/{id}")
    public ResponseEntity<AdminPanel> getById(@PathVariable String id) {
        return adminPanelService.getById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /** GET /admin-panel/pais/{pais} — por país */
    @GetMapping("/pais/{pais}")
    public ResponseEntity<AdminPanel> getByPais(@PathVariable String pais) {
        return adminPanelService.getByPais(pais)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/limits/pais/{pais}")
    public ResponseEntity<AdminMembershipLimitsDto> getLimitsByPais(@PathVariable String pais) {
        return adminPanelService.getLimitsByPais(pais)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /** POST /admin-panel/login — verificar credenciales */
    @PostMapping("/login")
    public ResponseEntity<AdminPanel> login(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");
        return adminPanelService.login(username, password)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.status(401).build());
    }

    /** PUT /admin-panel/{id} — actualizar nombre, username, password */
    @PutMapping("/{id}")
    public ResponseEntity<AdminPanel> update(@PathVariable String id,
                                             @RequestBody Map<String, String> body) {
        return adminPanelService.update(
                id,
                body.get("nombre"),
                body.get("username"),
                body.get("password")
        ).map(ResponseEntity::ok)
         .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}/limits")
    public ResponseEntity<AdminMembershipLimitsDto> updateLimits(@PathVariable String id,
                                                                 @RequestBody AdminMembershipLimitsDto payload) {
        return adminPanelService.updateLimits(id, payload)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /** GET /admin-panel/pais/{pais}/mensaje — mensaje burbuja (público, lo usa el login) */
    @GetMapping("/pais/{pais}/mensaje")
    public ResponseEntity<Map<String, String>> getMensaje(@PathVariable String pais) {
        return adminPanelService.getByPais(pais)
                .map(ap -> ResponseEntity.ok(Map.of("mensaje", ap.getMensajeBurbuja() != null ? ap.getMensajeBurbuja() : "")))
                .orElse(ResponseEntity.ok(Map.of("mensaje", "")));
    }

    /** PUT /admin-panel/{id}/mensaje — actualiza el mensaje desde el panel admin */
    @PutMapping("/{id}/mensaje")
    public ResponseEntity<?> updateMensaje(@PathVariable String id,
                                           @RequestBody Map<String, String> body) {
        String raw = body.get("mensaje");
        // Strip HTML tags and enforce max length to prevent stored XSS
        String sanitized = raw == null ? "" : raw.replaceAll("<[^>]*>", "").trim();
        if (sanitized.length() > 200) {
            return ResponseEntity.badRequest().body(Map.of("error", "El mensaje no puede superar 200 caracteres."));
        }
        try {
            adminPanelService.updateMensaje(id, sanitized);
            // adminSseService.broadcastPublic("mensaje-updated", Map.of("mensaje", sanitized)); // SSE público reemplazado por polling
            return ResponseEntity.ok(Map.of("ok", true));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    /**
     * GET /admin-panel/fx-rate/{moneda}
     * Consulta la cotización en tiempo real para la moneda indicada (ej. ARS, UYU, COP).
     * fromApi=true si vino de la API live; false si es el fallback de properties.
     */
    @GetMapping("/fx-rate/{moneda}")
    public ResponseEntity<Map<String, Object>> getFxRate(@PathVariable String moneda) {
        try {
            Map<String, Object> fresh = fxRateService.fetchFreshRate(moneda);
            return ResponseEntity.ok(Map.of(
                    "rate",    fresh.get("rate"),
                    "moneda",  moneda,
                    "fromApi", fresh.get("fromApi")));
        } catch (Exception e) {
            return ResponseEntity.ok(Map.of("moneda", moneda, "fromApi", false, "error", e.getMessage()));
        }
    }

    /** GET /admin-panel/verificaciones-pendientes — solo PENDING_WHATSAPP (retrocompatibilidad) */
    @GetMapping("/verificaciones-pendientes")
    public ResponseEntity<List<EmpresaVerificacionAdminDto>> getVerificacionesPendientes() {
        return ResponseEntity.ok(verificacionService.getPendingWhatsAppAdmin());
    }

    /** GET /admin-panel/verificaciones — todos los estados */
    @GetMapping("/verificaciones")
    public ResponseEntity<List<EmpresaVerificacionAdminDto>> getVerificaciones() {
        return ResponseEntity.ok(verificacionService.getAllAdmin());
    }

    /** POST /admin-panel/verificaciones/{id}/activar — admin activa verificación pendiente */
    @PostMapping("/verificaciones/{id}/activar")
    public ResponseEntity<?> activarVerificacion(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(verificacionService.activarVerificacion(id));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** PUT /admin-panel/verificaciones/{id}/cancelar — admin cancela con motivo */
    @PutMapping("/verificaciones/{id}/cancelar")
    public ResponseEntity<?> cancelarVerificacion(@PathVariable Long id,
                                                   @RequestBody(required = false) Map<String, Object> body) {
        try {
            String reason = body != null ? body.getOrDefault("reason", "").toString() : "";
            return ResponseEntity.ok(verificacionService.cancelarVerificacion(id, reason));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** DELETE /admin-panel/verificaciones/{id} — admin elimina registro */
    @DeleteMapping("/verificaciones/{id}")
    public ResponseEntity<?> eliminarVerificacion(@PathVariable Long id) {
        try {
            verificacionService.eliminarVerificacion(id);
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** DELETE /admin-panel/{id} — solo backend, no expuesto en frontend */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        adminPanelService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
