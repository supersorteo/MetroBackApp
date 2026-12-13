package com.example.bdMetro.controller;

import com.example.bdMetro.entity.Empresa;
import com.example.bdMetro.entity.EmpresaVerificacion;
import com.example.bdMetro.services.EmpresaService;
import com.example.bdMetro.services.EmpresaVerificacionService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api")
public class EmpresaVerificacionController {

    @Autowired
    private EmpresaVerificacionService verificacionService;

    @Autowired
    private EmpresaService empresaService;

    /** Estado actual de verificación de una empresa */
    @GetMapping("/empresa-verificacion/{empresaId}")
    public ResponseEntity<?> getVerificacion(@PathVariable Long empresaId) {
        Optional<EmpresaVerificacion> ev = verificacionService.getLatest(empresaId);
        return ev.map(ResponseEntity::ok)
                 .orElse(ResponseEntity.notFound().build());
    }

    /** Inicia verificación por WhatsApp — crea registro PENDING_WHATSAPP */
    @PostMapping("/empresa-verificacion/{empresaId}/iniciar")
    public ResponseEntity<?> iniciarVerificacion(
            @PathVariable Long empresaId,
            @RequestBody Map<String, Object> body,
            HttpServletRequest request) {
        String userCode = request.getHeader("X-User-Code");
        if (userCode == null || userCode.isBlank()) {
            return ResponseEntity.status(401).body(Map.of("error", "Autenticación requerida"));
        }
        try {
            int planMonths = Integer.parseInt(body.getOrDefault("planMonths", 3).toString());
            EmpresaVerificacion ev = verificacionService.iniciarVerificacion(empresaId, planMonths, userCode);
            return ResponseEntity.ok(ev);
        } catch (SecurityException e) {
            return ResponseEntity.status(403).body(Map.of("error", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** Usuario: descarta una cancelación (elimina el registro CANCELLED) */
    @DeleteMapping("/empresa-verificacion/{empresaId}/cancelacion")
    public ResponseEntity<?> descartarCancelacion(
            @PathVariable Long empresaId,
            HttpServletRequest request) {
        String userCode = request.getHeader("X-User-Code");
        if (userCode == null || userCode.isBlank()) {
            return ResponseEntity.status(401).body(Map.of("error", "Autenticación requerida"));
        }
        try {
            verificacionService.descartarCancelacion(empresaId, userCode);
            return ResponseEntity.ok(Map.of("ok", true));
        } catch (SecurityException e) {
            return ResponseEntity.status(403).body(Map.of("error", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** Perfil público de empresa por slug — solo si tiene verificación activa */
    @GetMapping("/empresa/public/{slug}")
    public ResponseEntity<?> getEmpresaPublica(@PathVariable String slug) {
        return empresaService.getEmpresaBySlug(slug).map(empresa -> {
            Optional<EmpresaVerificacion> verif = verificacionService.getActiveVerificacion(empresa.getId());
            if (verif.isEmpty()) {
                return ResponseEntity.notFound().<Map<String, Object>>build();
            }
            Map<String, Object> response = buildPublicProfile(empresa, verif.get());
            return ResponseEntity.ok(response);
        }).orElse(ResponseEntity.notFound().build());
    }

    private Map<String, Object> buildPublicProfile(Empresa empresa, EmpresaVerificacion verif) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", empresa.getId());
        map.put("name", empresa.getName());
        map.put("slug", empresa.getSlug());
        map.put("phone", empresa.getPhone());
        map.put("email", empresa.getEmail());
        map.put("description", empresa.getDescription());
        map.put("logoUrl", empresa.getLogoUrl());
        map.put("website", empresa.getWebsite());
        map.put("cuilCuit", empresa.getCuilCuit());
        map.put("instagram", empresa.getInstagram());
        map.put("facebook", empresa.getFacebook());
        map.put("tiktok", empresa.getTiktok());
        map.put("primaryColor", empresa.getPrimaryColor());
        map.put("secondaryColor", empresa.getSecondaryColor());
        map.put("secondaryColor2", empresa.getSecondaryColor2());
        map.put("textColor", empresa.getTextColor());
        map.put("gradientAngle", empresa.getGradientAngle());
        if (verif != null) {
            Map<String, Object> verifMap = new LinkedHashMap<>();
            verifMap.put("status", verif.getStatus());
            verifMap.put("startsAt", verif.getStartsAt());
            verifMap.put("expiresAt", verif.getExpiresAt());
            map.put("verificacion", verifMap);
        } else {
            map.put("verificacion", null);
        }
        return map;
    }
}
