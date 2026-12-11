package com.example.bdMetro.services;

import com.example.bdMetro.dto.EmpresaVerificacionAdminDto;
import com.example.bdMetro.entity.Empresa;
import com.example.bdMetro.entity.EmpresaVerificacion;
import com.example.bdMetro.repository.EmpresaVerificacionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class EmpresaVerificacionService {

    @Autowired
    private EmpresaVerificacionRepository repo;

    @Autowired
    private EmpresaService empresaService;

    @Autowired
    private AdminPanelService adminPanelService;

    public Optional<EmpresaVerificacion> getLatest(Long empresaId) {
        return repo.findTopByEmpresaIdOrderByCreatedAtDesc(empresaId);
    }

    public Optional<EmpresaVerificacion> getActiveVerificacion(Long empresaId) {
        return repo.findTopByEmpresaIdOrderByCreatedAtDesc(empresaId)
                .filter(v -> "ACTIVE".equals(v.getStatus()))
                .filter(v -> v.getExpiresAt() == null || v.getExpiresAt().isAfter(Instant.now()));
    }

    public List<EmpresaVerificacion> getPendingWhatsApp() {
        return repo.findByStatus("PENDING_WHATSAPP");
    }

    public List<EmpresaVerificacionAdminDto> getPendingWhatsAppAdmin() {
        return repo.findByStatus("PENDING_WHATSAPP").stream().map(ev -> {
            EmpresaVerificacionAdminDto dto = new EmpresaVerificacionAdminDto();
            dto.setId(ev.getId());
            dto.setEmpresaId(ev.getEmpresaId());
            dto.setPlanMonths(ev.getPlanMonths());
            dto.setAmountUsd(ev.getAmountUsd());
            dto.setCreatedAt(ev.getCreatedAt() != null ? ev.getCreatedAt().toString() : null);
            dto.setStatus(ev.getStatus());
            empresaService.getEmpresaById(ev.getEmpresaId()).ifPresent(e -> {
                dto.setEmpresaNombre(e.getName());
                dto.setCuilCuit(e.getCuilCuit());
            });
            return dto;
        }).collect(Collectors.toList());
    }

    @Transactional
    public EmpresaVerificacion iniciarVerificacion(Long empresaId, int planMonths, String pais) {
        Empresa empresa = empresaService.getEmpresaById(empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada"));

        // Verificar que el nombre de empresa tenga los datos mínimos
        if (empresa.getCuilCuit() == null || empresa.getCuilCuit().isBlank()) {
            throw new IllegalArgumentException("La empresa requiere CUIT/RUT para verificarse.");
        }

        BigDecimal precio = resolverPrecio(planMonths, pais);

        EmpresaVerificacion ev = new EmpresaVerificacion();
        ev.setEmpresaId(empresaId);
        ev.setPlanMonths(planMonths);
        ev.setAmountUsd(precio);
        ev.setPaymentMethod("WHATSAPP");
        ev.setStatus("PENDING_WHATSAPP");
        ev.setCreatedAt(Instant.now());
        return repo.save(ev);
    }

    @Transactional
    public EmpresaVerificacion activarVerificacion(Long id) {
        EmpresaVerificacion ev = repo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Verificación no encontrada"));
        ev.setStatus("ACTIVE");
        ev.setStartsAt(Instant.now());
        ev.setExpiresAt(Instant.now().plus(ev.getPlanMonths() * 30L, ChronoUnit.DAYS));
        return repo.save(ev);
    }

    /** Retorna la verificación más reciente por empresa, indexada por empresaId */
    public Map<Long, EmpresaVerificacion> getLatestPerEmpresa(List<Long> empresaIds) {
        List<EmpresaVerificacion> all = repo.findByEmpresaIdIn(empresaIds);
        Map<Long, EmpresaVerificacion> result = new java.util.LinkedHashMap<>();
        // Para cada empresaId, guardar solo la más reciente (ya ordenadas desc por createdAt en memoria)
        all.stream()
           .sorted(java.util.Comparator.comparing(
               ev -> ev.getCreatedAt() != null ? ev.getCreatedAt() : Instant.EPOCH,
               java.util.Comparator.reverseOrder()))
           .forEach(ev -> result.putIfAbsent(ev.getEmpresaId(), ev));
        return result;
    }

    /** Todos los registros para el panel admin, ordenados por fecha desc */
    public List<EmpresaVerificacionAdminDto> getAllAdmin() {
        return repo.findAllByOrderByCreatedAtDesc().stream().map(ev -> {
            EmpresaVerificacionAdminDto dto = new EmpresaVerificacionAdminDto();
            dto.setId(ev.getId());
            dto.setEmpresaId(ev.getEmpresaId());
            dto.setPlanMonths(ev.getPlanMonths());
            dto.setAmountUsd(ev.getAmountUsd());
            dto.setCreatedAt(ev.getCreatedAt() != null ? ev.getCreatedAt().toString() : null);
            Instant expiresAt = ev.getExpiresAt();
            if (expiresAt == null && "ACTIVE".equals(ev.getStatus())) {
                Instant base = ev.getStartsAt() != null ? ev.getStartsAt() : ev.getCreatedAt();
                if (base != null) expiresAt = base.plus(ev.getPlanMonths() * 30L, ChronoUnit.DAYS);
            }
            dto.setExpiresAt(expiresAt != null ? expiresAt.toString() : null);
            dto.setStatus(ev.getStatus());
            empresaService.getEmpresaById(ev.getEmpresaId()).ifPresent(e -> {
                dto.setEmpresaNombre(e.getName());
                dto.setCuilCuit(e.getCuilCuit());
            });
            return dto;
        }).collect(Collectors.toList());
    }

    @Transactional
    public EmpresaVerificacion cancelarVerificacion(Long id) {
        EmpresaVerificacion ev = repo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Verificación no encontrada"));
        ev.setStatus("CANCELLED");
        return repo.save(ev);
    }

    @Transactional
    public void eliminarVerificacion(Long id) {
        if (!repo.existsById(id)) {
            throw new IllegalArgumentException("Verificación no encontrada");
        }
        repo.deleteById(id);
    }

    private BigDecimal resolverPrecio(int planMonths, String pais) {
        return adminPanelService.getByPais(pais).map(admin -> switch (planMonths) {
            case 3  -> admin.getPrecioVerif3mUsd();
            case 6  -> admin.getPrecioVerif6mUsd();
            case 12 -> admin.getPrecioVerif12mUsd();
            default -> throw new IllegalArgumentException("Plan no válido: " + planMonths);
        }).orElseGet(() -> switch (planMonths) {
            case 3  -> new BigDecimal("8.00");
            case 6  -> new BigDecimal("14.00");
            case 12 -> new BigDecimal("21.00");
            default -> throw new IllegalArgumentException("Plan no válido: " + planMonths);
        });
    }
}
