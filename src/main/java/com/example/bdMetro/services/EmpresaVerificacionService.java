package com.example.bdMetro.services;

import com.example.bdMetro.dto.EmpresaVerificacionAdminDto;
import com.example.bdMetro.entity.AccessCode;
import com.example.bdMetro.entity.Empresa;
import com.example.bdMetro.entity.EmpresaVerificacion;
import com.example.bdMetro.payments.service.FxRateService;
import com.example.bdMetro.repository.AccessCodeRepository;
import com.example.bdMetro.repository.EmpresaVerificacionRepository;
import com.example.bdMetro.util.CountryCatalog;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashMap;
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

    @Autowired
    private AdminSseService adminSseService;

    @Autowired
    private AccessCodeRepository accessCodeRepository;

    @Autowired
    private FxRateService fxRateService;

    public Optional<EmpresaVerificacion> getLatest(Long empresaId) {
        return repo.findTopByEmpresaIdOrderByCreatedAtDesc(empresaId);
    }

    public String efectiveStatus(EmpresaVerificacion ev) {
        if ("ACTIVE".equals(ev.getStatus()) && ev.getExpiresAt() != null && !ev.getExpiresAt().isAfter(Instant.now())) {
            return "EXPIRED";
        }
        return ev.getStatus();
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
            dto.setExpiresAt(ev.getExpiresAt() != null ? ev.getExpiresAt().toString() : null);
            dto.setStatus(ev.getStatus());
            empresaService.getEmpresaById(ev.getEmpresaId()).ifPresent(e -> {
                dto.setEmpresaNombre(e.getName());
                dto.setCuilCuit(e.getCuilCuit());
            });
            return dto;
        }).collect(Collectors.toList());
    }

    @Transactional
    public EmpresaVerificacion iniciarVerificacion(Long empresaId, int planMonths, String userCode) {
        Empresa empresa = empresaService.getEmpresaById(empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada"));

        if (!empresa.getUserCode().equals(userCode)) {
            throw new SecurityException("No autorizado: la empresa no pertenece a este usuario");
        }

        if (empresa.getCuilCuit() == null || empresa.getCuilCuit().isBlank()) {
            throw new IllegalArgumentException("La empresa requiere CUIT/RUT para verificarse.");
        }

        AccessCode ac = accessCodeRepository.findByCode(userCode);
        String pais = (ac != null && ac.getPais() != null) ? ac.getPais() : "AR";

        BigDecimal precio = resolverPrecio(planMonths, pais);

        EmpresaVerificacion ev = new EmpresaVerificacion();
        ev.setEmpresaId(empresaId);
        ev.setPlanMonths(planMonths);
        ev.setAmountUsd(precio);
        ev.setPaymentMethod("WHATSAPP");
        ev.setStatus("PENDING_WHATSAPP");
        ev.setCreatedAt(Instant.now());
        EmpresaVerificacion saved = repo.save(ev);

        adminSseService.broadcast("verificacion-solicitada", Map.of("pais", pais));

        return saved;
    }

    @Transactional
    public EmpresaVerificacion activarVerificacion(Long id) {
        EmpresaVerificacion ev = repo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Verificación no encontrada"));
        if (!"PENDING_WHATSAPP".equals(ev.getStatus())) {
            throw new IllegalStateException("Solo se puede activar una verificación pendiente (PENDING_WHATSAPP)");
        }
        ev.setStatus("ACTIVE");
        ev.setStartsAt(Instant.now());
        ev.setExpiresAt(Instant.now().plus(ev.getPlanMonths() * 30L, ChronoUnit.DAYS));
        return repo.save(ev);
    }

    /** Retorna la verificación más reciente por empresa, indexada por empresaId */
    public Map<Long, EmpresaVerificacion> getLatestPerEmpresa(List<Long> empresaIds) {
        List<EmpresaVerificacion> all = repo.findByEmpresaIdIn(empresaIds);
        Map<Long, EmpresaVerificacion> result = new LinkedHashMap<>();
        all.stream()
           .sorted(Comparator.comparing(
               ev -> ev.getCreatedAt() != null ? ev.getCreatedAt() : Instant.EPOCH,
               Comparator.reverseOrder()))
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
            boolean vencida = "ACTIVE".equals(ev.getStatus()) && expiresAt != null && !expiresAt.isAfter(Instant.now());
            dto.setStatus(vencida ? "EXPIRED" : ev.getStatus());
            empresaService.getEmpresaById(ev.getEmpresaId()).ifPresent(e -> {
                dto.setEmpresaNombre(e.getName());
                dto.setCuilCuit(e.getCuilCuit());
                dto.setEmpresaPhone(e.getPhone());
                AccessCode ac = accessCodeRepository.findByCode(e.getUserCode());
                String pais = (ac != null && ac.getPais() != null) ? ac.getPais() : null;
                String moneda = resolverMoneda(pais);
                dto.setMoneda(moneda);
                if (ev.getAmountUsd() != null) {
                    dto.setPrecioLocal(fxRateService.convertFromUsd(ev.getAmountUsd(), moneda));
                }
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

    public String resolveCountryForEmpresa(Long empresaId) {
        return empresaService.getEmpresaById(empresaId)
                .map(e -> accessCodeRepository.findByCodeIgnoreCase(e.getUserCode()))
                .map(AccessCode::getPais)
                .map(CountryCatalog::normalizeCode)
                .orElse("AR");
    }

    public java.util.Optional<String> resolveCountryForVerificacion(Long id) {
        return repo.findById(id).map(ev -> resolveCountryForEmpresa(ev.getEmpresaId()));
    }

    public String resolveCountryForUser(String userCode) {
        AccessCode ac = accessCodeRepository.findByCode(userCode);
        return (ac != null && ac.getPais() != null) ? CountryCatalog.normalizeCode(ac.getPais()) : "AR";
    }

    public void validarEmpresaParaPago(Long empresaId, String userCode) {
        Empresa empresa = empresaService.getEmpresaById(empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada"));
        if (!empresa.getUserCode().equals(userCode)) {
            throw new SecurityException("No autorizado: la empresa no pertenece a este usuario");
        }
        if (empresa.getCuilCuit() == null || empresa.getCuilCuit().isBlank()) {
            throw new IllegalStateException("La empresa debe tener CUIT/RUT para activar la verificación");
        }
    }

    @Transactional
    public EmpresaVerificacion iniciarVerificacionOnline(Long empresaId, int planMonths,
                                                          String userCode, String provider,
                                                          String countryCode) {
        Empresa empresa = empresaService.getEmpresaById(empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada"));

        if (!empresa.getUserCode().equals(userCode)) {
            throw new SecurityException("No autorizado: la empresa no pertenece a este usuario");
        }
        if (empresa.getCuilCuit() == null || empresa.getCuilCuit().isBlank()) {
            throw new IllegalStateException("La empresa debe tener CUIT/RUT para activar la verificación");
        }

        BigDecimal precio = resolverPrecio(planMonths, countryCode != null ? countryCode : "AR");

        EmpresaVerificacion ev = new EmpresaVerificacion();
        ev.setEmpresaId(empresaId);
        ev.setPlanMonths(planMonths);
        ev.setAmountUsd(precio);
        ev.setPaymentMethod(provider);
        ev.setStatus("ACTIVE");
        ev.setCreatedAt(Instant.now());
        ev.setStartsAt(Instant.now());
        ev.setExpiresAt(Instant.now().plus(planMonths * 30L, ChronoUnit.DAYS));
        EmpresaVerificacion saved = repo.save(ev);

        adminSseService.broadcast("verificacion-activada-online", Map.of("provider", provider));

        return saved;
    }

    public BigDecimal getPrecioUsd(int planMonths, String pais) {
        return resolverPrecio(planMonths, pais);
    }

    @Transactional
    public void eliminarVerificacion(Long id) {
        if (!repo.existsById(id)) {
            throw new IllegalArgumentException("Verificación no encontrada");
        }
        repo.deleteById(id);
    }

    @Transactional
    public void descartarCancelacion(Long empresaId, String userCode) {
        Empresa empresa = empresaService.getEmpresaById(empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada"));
        if (!empresa.getUserCode().equals(userCode)) {
            throw new SecurityException("No autorizado");
        }
        repo.findTopByEmpresaIdOrderByCreatedAtDesc(empresaId).ifPresent(ev -> {
            if ("CANCELLED".equals(ev.getStatus())) {
                repo.delete(ev);
            }
        });
    }

    private String resolverMoneda(String pais) {
        if (pais == null) return "USD";
        return switch (CountryCatalog.normalizeCode(pais)) {
            case "AR" -> "ARS";
            case "UY" -> "UYU";
            case "CO" -> "COP";
            default   -> "USD";
        };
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
