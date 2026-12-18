package com.example.bdMetro.controller;

import com.example.bdMetro.configuration.AdminAuthInterceptor;
import com.example.bdMetro.configuration.AdminTokenService;
import com.example.bdMetro.services.AdminScopeService;

import com.example.bdMetro.entity.AjustePrecioMaterialAdminHistorial;
import com.example.bdMetro.services.AjustePrecioMaterialAdminService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ajuste-precio-material-admin")
public class AjustePrecioMaterialAdminController {

    @Autowired
    private AjustePrecioMaterialAdminService service;

    @GetMapping("/{pais}")
    public ResponseEntity<Map<String, Object>> getFactor(@PathVariable String pais) {
        return ResponseEntity.ok(service.getFactor(pais));
    }

    private static final java.util.Set<String> TIPOS_VALIDOS =
            java.util.Set.of("subir", "bajar", "reestablecer");

    @PostMapping
    public ResponseEntity<Map<String, Object>> aplicarAjuste(@RequestBody Map<String, Object> body,
            @RequestAttribute(name = AdminAuthInterceptor.CLAIMS_ATTR, required = false) AdminTokenService.Claims claims) {
        AdminScopeService.require(claims, (String) body.get("pais"));
        String pais = (String) body.get("pais");
        String tipo = (String) body.get("tipo");

        if (pais == null || pais.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "pais es obligatorio"));
        }
        if (tipo == null || !TIPOS_VALIDOS.contains(tipo)) {
            return ResponseEntity.badRequest().body(Map.of("error", "tipo debe ser subir, bajar o reestablecer"));
        }

        BigDecimal porcentaje = null;
        if (body.get("porcentaje") != null) {
            try {
                porcentaje = new BigDecimal(body.get("porcentaje").toString());
            } catch (NumberFormatException e) {
                return ResponseEntity.badRequest().body(Map.of("error", "porcentaje invalido"));
            }
        }

        if (!"reestablecer".equals(tipo)) {
            if (porcentaje == null || porcentaje.compareTo(BigDecimal.ZERO) <= 0) {
                return ResponseEntity.badRequest().body(Map.of("error", "porcentaje debe ser mayor a 0"));
            }
            BigDecimal limite = "bajar".equals(tipo) ? new BigDecimal("100") : new BigDecimal("500");
            if (porcentaje.compareTo(limite) > 0) {
                return ResponseEntity.badRequest().body(Map.of("error", "porcentaje supera el limite permitido (" + limite + ")"));
            }
        }

        return ResponseEntity.ok(service.aplicarAjuste(pais, tipo, porcentaje));
    }

    @GetMapping("/{pais}/historial")
    public ResponseEntity<List<AjustePrecioMaterialAdminHistorial>> getHistorial(@PathVariable String pais) {
        return ResponseEntity.ok(service.getHistorial(pais));
    }
}
