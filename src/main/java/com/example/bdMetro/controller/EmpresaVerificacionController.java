package com.example.bdMetro.controller;

import com.example.bdMetro.entity.Empresa;
import com.example.bdMetro.entity.EmpresaVerificacion;
import com.example.bdMetro.services.EmpresaService;
import com.example.bdMetro.services.EmpresaVerificacionService;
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
            @RequestBody Map<String, Object> body) {
        try {
            int planMonths = Integer.parseInt(body.getOrDefault("planMonths", 3).toString());
            String pais = body.getOrDefault("pais", "AR").toString();
            EmpresaVerificacion ev = verificacionService.iniciarVerificacion(empresaId, planMonths, pais);
            return ResponseEntity.ok(ev);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** Admin activa una verificación pendiente */
    @PostMapping("/empresa-verificacion/{id}/activar")
    public ResponseEntity<?> activarVerificacion(@PathVariable Long id) {
        try {
            EmpresaVerificacion ev = verificacionService.activarVerificacion(id);
            return ResponseEntity.ok(ev);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** Cancela una verificación — status pasa a CANCELLED */
    @PutMapping("/empresa-verificacion/{id}/cancelar")
    public ResponseEntity<?> cancelarVerificacion(@PathVariable Long id) {
        try {
            EmpresaVerificacion ev = verificacionService.cancelarVerificacion(id);
            return ResponseEntity.ok(ev);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** Elimina el registro de verificación (no elimina la empresa) */
    @DeleteMapping("/empresa-verificacion/{id}")
    public ResponseEntity<?> eliminarVerificacion(@PathVariable Long id) {
        try {
            verificacionService.eliminarVerificacion(id);
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** Perfil público de empresa por slug — sin autenticación */
    @GetMapping("/empresa/public/{slug}")
    public ResponseEntity<?> getEmpresaPublica(@PathVariable String slug) {
        return empresaService.getEmpresaBySlug(slug).map(empresa -> {
            Optional<EmpresaVerificacion> verif = verificacionService.getActiveVerificacion(empresa.getId());
            Map<String, Object> response = buildPublicProfile(empresa, verif.orElse(null));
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
