package com.example.bdMetro.controller;

import com.example.bdMetro.configuration.AdminAuthInterceptor;
import com.example.bdMetro.configuration.AdminTokenService;
import com.example.bdMetro.dto.AdminMembershipLimitsDto;
import com.example.bdMetro.dto.EmpresaVerificacionAdminDto;
import com.example.bdMetro.entity.AdminPanel;
import com.example.bdMetro.payments.service.FxRateService;
import com.example.bdMetro.services.AdminPanelService;
import com.example.bdMetro.services.AdminScopeService;
import com.example.bdMetro.services.AdminSseService;
import com.example.bdMetro.services.EmpresaVerificacionService;
import com.example.bdMetro.services.PdfMensualService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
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
    private AdminTokenService tokenService;

    @Autowired
    private com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    @org.springframework.beans.factory.annotation.Value("${admin.token.ttl-minutes:480}")
    private long tokenTtlMinutes;

    @Autowired
    private AdminSseService adminSseService;

    @Autowired
    private FxRateService fxRateService;

    @Autowired
    private EmpresaVerificacionService verificacionService;

    @Autowired
    private PdfMensualService pdfMensualService;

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
    public ResponseEntity<Map<String, Object>> login(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");
        return adminPanelService.login(username, password)
                .map(admin -> {
                    Map<String, Object> response = new java.util.LinkedHashMap<>(
                            objectMapper.convertValue(admin, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {}));
                    response.put("token", tokenService.issue(admin.getId(), AdminTokenService.ROLE_ADMIN, admin.getPais(), tokenTtlMinutes));
                    return ResponseEntity.ok(response);
                })
                .orElse(ResponseEntity.status(401).build());
    }

    /** PUT /admin-panel/{id} — actualizar nombre, username, password */
    @PutMapping("/{id}")
    public ResponseEntity<AdminPanel> update(@PathVariable String id,
                                             @RequestBody Map<String, String> body) {
        try {
            return adminPanelService.update(
                    id,
                    body.get("nombre"),
                    body.get("username"),
                    body.get("password"),
                    body.get("currentPassword")
            ).map(ResponseEntity::ok)
             .orElse(ResponseEntity.notFound().build());
        } catch (SecurityException e) {
            return ResponseEntity.status(403).build();
        }
    }

    @PutMapping("/{id}/limits")
    public ResponseEntity<AdminMembershipLimitsDto> updateLimits(@PathVariable String id,
                                                                 @RequestBody AdminMembershipLimitsDto payload) {
        return adminPanelService.updateLimits(id, payload)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/pais/{pais}/pdf-mensual")
    public ResponseEntity<Map<String, Object>> getPdfMensual(@PathVariable String pais) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noCache())
                .body(pdfMensualService.metadatos(pais));
    }

    @GetMapping("/pais/{pais}/pdf-mensual/archivo")
    public ResponseEntity<byte[]> getPdfMensualArchivo(@PathVariable String pais) {
        return pdfMensualService.archivo(pais)
                .map(p -> ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_PDF)
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + p.getNombreArchivo() + "\"")
                        .header("X-Content-Type-Options", "nosniff")
                        .cacheControl(CacheControl.noStore())
                        .eTag("\"" + p.getActualizadoEn().toString() + "\"")
                        .body(p.getContenido()))
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/pais/{pais}/pdf-mensual/datos")
    public ResponseEntity<Map<String, Object>> getPdfMensualDatos(@PathVariable String pais) {
        return pdfMensualService.archivo(pais)
                .map(p -> ResponseEntity.ok()
                        .cacheControl(CacheControl.noStore())
                        .<Map<String, Object>>body(Map.of(
                                "version", p.getActualizadoEn().toString(),
                                "contenido", p.getContenido())))
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}/pdf-mensual")
    public ResponseEntity<?> putPdfMensual(@PathVariable String id,
                                           @RequestParam("file") MultipartFile file,
                                           @RequestParam("mes") Integer mes,
                                           @RequestParam("anio") Integer anio,
                                           @RequestAttribute(name = AdminAuthInterceptor.CLAIMS_ATTR, required = false) AdminTokenService.Claims claims) {
        AdminPanel admin = adminPanelService.getById(id).orElse(null);
        if (admin == null) return ResponseEntity.notFound().build();
        AdminScopeService.require(claims, admin.getPais());
        try {
            return ResponseEntity.ok(pdfMensualService.guardar(admin.getPais(), file.getBytes(), file.getOriginalFilename(), mes, anio));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (java.io.IOException e) {
            return ResponseEntity.badRequest().body(Map.of("error", "No se pudo leer el archivo."));
        }
    }

    @DeleteMapping("/{id}/pdf-mensual")
    public ResponseEntity<?> deletePdfMensual(@PathVariable String id,
                                              @RequestAttribute(name = AdminAuthInterceptor.CLAIMS_ATTR, required = false) AdminTokenService.Claims claims) {
        AdminPanel admin = adminPanelService.getById(id).orElse(null);
        if (admin == null) return ResponseEntity.notFound().build();
        AdminScopeService.require(claims, admin.getPais());
        pdfMensualService.borrar(admin.getPais());
        return ResponseEntity.noContent().build();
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
    public ResponseEntity<List<EmpresaVerificacionAdminDto>> getVerificacionesPendientes(
            @RequestAttribute(name = AdminAuthInterceptor.CLAIMS_ATTR, required = false) AdminTokenService.Claims claims) {
        return ResponseEntity.ok(onlyOwnCountry(claims, verificacionService.getPendingWhatsAppAdmin()));
    }

    /** GET /admin-panel/verificaciones — todos los estados */
    @GetMapping("/verificaciones")
    public ResponseEntity<List<EmpresaVerificacionAdminDto>> getVerificaciones(
            @RequestAttribute(name = AdminAuthInterceptor.CLAIMS_ATTR, required = false) AdminTokenService.Claims claims) {
        return ResponseEntity.ok(onlyOwnCountry(claims, verificacionService.getAllAdmin()));
    }

    private List<EmpresaVerificacionAdminDto> onlyOwnCountry(AdminTokenService.Claims claims,
                                                             List<EmpresaVerificacionAdminDto> items) {
        if (!AdminScopeService.isRestricted(claims)) return items;
        return items.stream()
                .filter(v -> AdminScopeService.allows(claims, verificacionService.resolveCountryForEmpresa(v.getEmpresaId())))
                .toList();
    }

    private void requireVerificacionScope(AdminTokenService.Claims claims, Long id) {
        if (!AdminScopeService.isRestricted(claims)) return;
        verificacionService.resolveCountryForVerificacion(id)
                .ifPresent(pais -> AdminScopeService.require(claims, pais));
    }

    /** POST /admin-panel/verificaciones/{id}/activar — admin activa verificación pendiente */
    @PostMapping("/verificaciones/{id}/activar")
    public ResponseEntity<?> activarVerificacion(
            @PathVariable Long id,
            @RequestAttribute(name = AdminAuthInterceptor.CLAIMS_ATTR, required = false) AdminTokenService.Claims claims) {
        requireVerificacionScope(claims, id);
        try {
            return ResponseEntity.ok(verificacionService.activarVerificacion(id));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** PUT /admin-panel/verificaciones/{id}/cancelar — admin cancela verificacion */
    @PutMapping("/verificaciones/{id}/cancelar")
    public ResponseEntity<?> cancelarVerificacion(
            @PathVariable Long id,
            @RequestAttribute(name = AdminAuthInterceptor.CLAIMS_ATTR, required = false) AdminTokenService.Claims claims) {
        requireVerificacionScope(claims, id);
        try {
            return ResponseEntity.ok(verificacionService.cancelarVerificacion(id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** DELETE /admin-panel/verificaciones/{id} — admin elimina registro */
    @DeleteMapping("/verificaciones/{id}")
    public ResponseEntity<?> eliminarVerificacion(
            @PathVariable Long id,
            @RequestAttribute(name = AdminAuthInterceptor.CLAIMS_ATTR, required = false) AdminTokenService.Claims claims) {
        requireVerificacionScope(claims, id);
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
