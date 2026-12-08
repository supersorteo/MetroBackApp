package com.example.bdMetro.services;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.security.SecureRandom;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.bdMetro.dto.UserDataSummaryDto;
import com.example.bdMetro.entity.AccessCode;
import com.example.bdMetro.entity.Empresa;
import com.example.bdMetro.entity.UserSession;
import com.example.bdMetro.repository.AccessCodeRepository;
import com.example.bdMetro.repository.AjustePrecioListaRepository;
import com.example.bdMetro.repository.AjustePrecioPersonalizadaRepository;
import com.example.bdMetro.repository.CalculoMaterialRepository;
import com.example.bdMetro.repository.ClienteRepository;
import com.example.bdMetro.repository.EmpresaRepository;
import com.example.bdMetro.repository.LegacyCodeRepository;
import com.example.bdMetro.repository.PresupuestoRepository;
import com.example.bdMetro.repository.TareaPersonalizadaRepository;
import com.example.bdMetro.repository.UserSessionRepository;
import com.example.bdMetro.repository.UserTareaRepository;
import com.example.bdMetro.util.CountryCatalog;

@Service
@Transactional(readOnly = true)
public class AuthenticationService {
    @Autowired private AccessCodeRepository accessCodeRepository;
    @Autowired private EmpresaRepository empresaRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private PresupuestoRepository presupuestoRepository;
    @Autowired private UserTareaRepository userTareaRepository;
    @Autowired private TareaPersonalizadaRepository tareaPersonalizadaRepository;
    @Autowired private CalculoMaterialRepository calculoMaterialRepository;
    @Autowired private AjustePrecioListaRepository ajustePrecioListaRepository;
    @Autowired private AjustePrecioPersonalizadaRepository ajustePrecioPersonalizadaRepository;
    @Autowired private UserSessionRepository userSessionRepository;
    @Autowired private LegacyCodeRepository legacyCodeRepository;
    @Autowired private CloudinaryService cloudinaryService;
    @Autowired private AdminSseService adminSseService;

    private static final int MAX_DEVICES = 2;
    private static final int SESSION_TIMEOUT_MINUTES = 30;
    private static final SecureRandom SECURE_RNG = new SecureRandom();

    private String norm(String code) {
        return code == null ? null : code.trim().toUpperCase();
    }

    public String login(String code) {
        AccessCode accessCode = accessCodeRepository.findByCodeIgnoreCase(norm(code));
        if (accessCode == null) {
            return "Codigo no encontrado";
        } else if (accessCode.getEmail() == null) {
            return "Codigo existe pero no asignado a un usuario";
        } else if (accessCode.isDisabled()) {
            return "Codigo desactivado";
        } else {
            return accessCode.getEmail();
        }
    } 

    public List<AccessCode> getAllCodes() {
        return accessCodeRepository.findAll();
    }

    public List<AccessCode> getCodesByPais(String pais) {
        return accessCodeRepository.findByPaisIgnoreCaseAndLegacyFalse(CountryCatalog.displayName(pais));
    }

    @Cacheable(value = "accessCodes", key = "#code.toUpperCase()")
    public AccessCode getCode(String code) {
        return accessCodeRepository.findByCodeIgnoreCase(norm(code));
    }

    @CacheEvict(value = "accessCodes", key = "#code.toUpperCase()")
    public void evictAccessCode(String code) {}

    @CacheEvict(value = "accessCodes", key = "#code.toUpperCase()")
    @Transactional
    public AccessCode updateCode(String code, String email, String username, String telefono, String provincia, String pais) {
        String normalizedCode = norm(code);
        AccessCode accessCode = accessCodeRepository.findByCodeIgnoreCase(normalizedCode);
        if (accessCode == null) {
            throw new IllegalArgumentException("Este codigo no existe en la base de datos");
        }

        String normalizedEmail = normalizeEmail(email);
        AccessCode emailAssignedCode = normalizedEmail == null ? null : accessCodeRepository.findByEmail(normalizedEmail);
        if (emailAssignedCode != null && !emailAssignedCode.getCode().equals(normalizedCode)) {
            throw new IllegalArgumentException("Este email ya esta en la base de datos");
        }

        boolean firstAssignment = accessCode.getEmail() == null && normalizedEmail != null;
        accessCode.setEmail(normalizedEmail);
        if (telefono != null) accessCode.setTelefono(telefono);
        if (provincia != null) accessCode.setProvincia(provincia);
        if (pais != null) accessCode.setPais(resolveCountryForRegistration(accessCode.getPais(), pais));
        if (firstAssignment) {
            accessCode.setFechaRegistro(LocalDate.now());
            accessCode.setFechaVencimiento(calcularFechaVencimiento(normalizedCode));
        }
        return accessCodeRepository.save(accessCode);
    }

    @Transactional
    public AccessCode agregarCode(AccessCode accessCode) {
        accessCode.setCode(norm(accessCode.getCode()));
        validateCodeFormat(accessCode.getCode());
        AccessCode existingCode = accessCodeRepository.findByCodeIgnoreCase(accessCode.getCode());
        String normalizedEmail = normalizeEmail(accessCode.getEmail());
        AccessCode existingEmail = normalizedEmail == null ? null : accessCodeRepository.findByEmail(normalizedEmail);
        if (existingCode != null) {
            throw new IllegalArgumentException("Este codigo ya esta creado");
        }
        if (existingEmail != null) {
            throw new IllegalArgumentException("Este email ya esta creado");
        }
        accessCode.setEmail(normalizedEmail);
        accessCode.setPais(CountryCatalog.displayName(accessCode.getPais()));
        if (normalizedEmail != null) {
            accessCode.setFechaRegistro(LocalDate.now());
            accessCode.setFechaVencimiento(calcularFechaVencimiento(accessCode.getCode()));
        }
        return accessCodeRepository.save(accessCode);
    }

    @Transactional
    public List<AccessCode> agregarCodes(List<AccessCode> accessCodes) {
        for (AccessCode accessCode : accessCodes) {
            accessCode.setCode(norm(accessCode.getCode()));
            validateCodeFormat(accessCode.getCode());
            AccessCode existingCode = accessCodeRepository.findByCodeIgnoreCase(accessCode.getCode());
            if (existingCode != null) {
                throw new IllegalArgumentException("El codigo " + accessCode.getCode() + " ya esta creado");
            }
            accessCode.setEmail(normalizeEmail(accessCode.getEmail()));
            accessCode.setPais(CountryCatalog.displayName(accessCode.getPais()));
            if (accessCode.getEmail() != null) {
                accessCode.setFechaRegistro(LocalDate.now());
                accessCode.setFechaVencimiento(calcularFechaVencimiento(accessCode.getCode()));
            }
        }
        return accessCodeRepository.saveAll(accessCodes);
    }

    @CacheEvict(value = "accessCodes", key = "#accessCode.code.toUpperCase()")
    @Transactional
    public AccessCode addCode(AccessCode accessCode) {
        accessCode.setCode(norm(accessCode.getCode()));
        AccessCode existingCode = accessCodeRepository.findByCodeIgnoreCase(accessCode.getCode());
        if (existingCode == null) {
            throw new IllegalArgumentException("Codigo no encontrado");
        } else if (existingCode.getEmail() != null) {
            throw new IllegalArgumentException("Codigo ya tiene un email asignado");
        }

        String normalizedEmail = normalizeEmail(accessCode.getEmail());
        if (normalizedEmail == null) {
            throw new IllegalArgumentException("El email es obligatorio");
        }

        AccessCode emailAssignedCode = accessCodeRepository.findByEmail(normalizedEmail);
        if (emailAssignedCode != null) {
            throw new IllegalArgumentException("El email ya esta asignado a otro codigo");
        }

        existingCode.setEmail(normalizedEmail);
        existingCode.setTelefono(accessCode.getTelefono());
        existingCode.setProvincia(accessCode.getProvincia());
        existingCode.setPais(resolveCountryForRegistration(existingCode.getPais(), accessCode.getPais()));
        existingCode.setFechaRegistro(LocalDate.now());
        existingCode.setFechaVencimiento(calcularFechaVencimiento(existingCode.getCode()));
        return accessCodeRepository.save(existingCode);
    }

    private LocalDate calcularFechaVencimiento(String code) {
        validateCodeFormat(code);
        LocalDate fechaRegistro = LocalDate.now();
        return switch (code.length()) {
            case 5  -> fechaRegistro.plusMonths(3);
            case 6  -> fechaRegistro.plusMonths(6);
            default -> fechaRegistro.plusMonths(12);
        };
    }

    @CacheEvict(value = "accessCodes", key = "#code.toUpperCase()")
    @Transactional
    public AccessCode updatePreferences(String code, Long selectedEmpresaId, Long selectedClienteId) {
        AccessCode ac = accessCodeRepository.findByCodeIgnoreCase(norm(code));
        if (ac == null) throw new IllegalArgumentException("Codigo no encontrado");
        ac.setSelectedEmpresaId(selectedEmpresaId);
        ac.setSelectedClienteId(selectedClienteId);
        return accessCodeRepository.save(ac);
    }

    @CacheEvict(value = "accessCodes", key = "#code.toUpperCase()")
    @Transactional
    public void deleteCode(String code) {
        // findByCodeIgnoreCase obtiene la entidad con el PK real almacenado
        // (deleteById falla silenciosamente si el PK tiene distinto case en PostgreSQL).
        AccessCode ac = accessCodeRepository.findByCodeIgnoreCase(norm(code));
        if (ac != null) {
            // Eliminar sesiones antes de borrar el AccessCode para respetar la FK.
            userSessionRepository.deleteByAccessCodeCode(ac.getCode());
            accessCodeRepository.delete(ac);
        }
    }

    @CacheEvict(value = "accessCodes", key = "#ac.code.toUpperCase()")
    @Transactional
    public AccessCode save(AccessCode ac) {
        return accessCodeRepository.save(ac);
    }

    @Caching(evict = {
        @CacheEvict(value = "accessCodes", key = "#expiredCode.toUpperCase()"),
        @CacheEvict(value = "accessCodes", key = "#newCode.toUpperCase()")
    })
    @Transactional
    public AccessCode reactivateCode(String expiredCode, String newCode, String email, String deviceId) {
        String normExpired = norm(expiredCode);
        String normNew = norm(newCode);
        String normEmail = normalizeEmail(email);

        AccessCode expired = accessCodeRepository.findByCodeIgnoreCase(normExpired);
        if (expired == null)
            throw new IllegalArgumentException("El código anterior no existe.");
        if (expired.getEmail() == null)
            throw new IllegalArgumentException("El código anterior no tiene usuario asociado.");
        if (!expired.getEmail().equals(normEmail))
            throw new IllegalArgumentException("El email no coincide con el registrado para ese código.");

        AccessCode newAc = accessCodeRepository.findByCodeIgnoreCase(normNew);
        if (newAc == null)
            throw new IllegalArgumentException("El nuevo código no existe.");
        if (newAc.getEmail() != null)
            throw new IllegalArgumentException("El nuevo código ya está asignado a otro usuario.");

        // Capturar datos antes de modificar el código vencido
        String emailToTransfer     = expired.getEmail();
        String telefonoToTransfer  = expired.getTelefono();
        String provinciaToTransfer = expired.getProvincia();
        String paisToTransfer      = expired.getPais();

        // Transferir todos los datos al nuevo código
        empresaRepository.updateUserCode(normExpired, normNew);
        clienteRepository.updateUserCode(normExpired, normNew);
        presupuestoRepository.updateUserCode(normExpired, normNew);
        tareaPersonalizadaRepository.updateUserCode(normExpired, normNew);
        userTareaRepository.updateUserCode(normExpired, normNew);
        calculoMaterialRepository.updateUserCode(normExpired, normNew);
        ajustePrecioListaRepository.updateUserCode(normExpired, normNew);
        ajustePrecioPersonalizadaRepository.updateUserCode(normExpired, normNew);

        // Liberar el email del código vencido ANTES de asignarlo al nuevo para evitar
        // violación del constraint UNIQUE en email (Hibernate puede ordenar el INSERT
        // del nuevo antes del DELETE del viejo dentro del mismo flush)
        expired.setEmail(null);
        accessCodeRepository.saveAndFlush(expired);

        // Copiar perfil al nuevo código
        newAc.setEmail(emailToTransfer);
        newAc.setTelefono(telefonoToTransfer);
        newAc.setProvincia(provinciaToTransfer);
        if (newAc.getPais() == null || newAc.getPais().isBlank()) {
            newAc.setPais(paisToTransfer);
        }
        newAc.setSelectedEmpresaId(expired.getSelectedEmpresaId());
        newAc.setSelectedClienteId(expired.getSelectedClienteId());
        newAc.setMaxDevices(expired.getMaxDevices());
        newAc.setFechaRegistro(LocalDate.now());
        newAc.setFechaVencimiento(calcularFechaVencimiento(normNew));
        accessCodeRepository.save(newAc);

        // Limpiar sesiones del código vencido antes de eliminarlo (FK constraint)
        userSessionRepository.deleteByAccessCodeCode(normExpired);

        // Eliminar el código vencido — el slot ya cumplió su ciclo de vida
        accessCodeRepository.delete(expired);

        // Crear sesión para el dispositivo que hizo la reactivación para que no quede deslogueado
        if (deviceId != null && !deviceId.isBlank()) {
            String token = loginWithDevice(normNew, deviceId);
            newAc.setSessionToken(token);
        }

        return newAc;
    }

    @Transactional
    public int cleanExpiredDataOlderThan(int days) {
        LocalDate cutoff = LocalDate.now().minusDays(days);
        List<AccessCode> toClean = accessCodeRepository.findExpiredWithEmail(cutoff);
        for (AccessCode ac : toClean) {
            deleteUserData(ac.getCode());
        }
        return toClean.size();
    }

    @CacheEvict(value = "accessCodes", key = "#code.toUpperCase()")
    @Transactional
    public AccessCode disableCode(String code) {
        AccessCode ac = accessCodeRepository.findByCodeIgnoreCase(norm(code));
        if (ac == null) throw new IllegalArgumentException("Codigo no encontrado");
        ac.setDisabled(true);
        return accessCodeRepository.save(ac);
    }

    @CacheEvict(value = "accessCodes", key = "#code.toUpperCase()")
    @Transactional
    public AccessCode enableCode(String code) {
        AccessCode ac = accessCodeRepository.findByCodeIgnoreCase(norm(code));
        if (ac == null) throw new IllegalArgumentException("Codigo no encontrado");
        ac.setDisabled(false);
        return accessCodeRepository.save(ac);
    }

    public UserDataSummaryDto getUserDataSummary(String code) {
        AccessCode ac = accessCodeRepository.findByCodeIgnoreCase(norm(code));
        if (ac == null || ac.getEmail() == null) return null;
        long empresas   = empresaRepository.countByUserCode(code);
        long clientes   = clienteRepository.countByUserCode(code);
        long presupuestos = presupuestoRepository.countByClienteUserCode(code);
        long tareas     = tareaPersonalizadaRepository.countByUserCode(code);
        return new UserDataSummaryDto(ac.getEmail(), empresas, clientes, presupuestos, tareas);
    }

    @CacheEvict(value = "accessCodes", key = "#code.toUpperCase()")
    @Transactional
    public void deleteUserData(String code) {
        // 1. IDs de clientes del usuario
        List<Long> clienteIds = clienteRepository.findIdsByUserCode(code);

        // 2. UserTareas (soft-delete por userCode)
        userTareaRepository.softDeleteAllByUserCode(code);

        // 3. Presupuestos (hard-delete por userCode — cubre presupuestos con clientes
        //    de otros usuarios y presupuestos sin cliente, que deleteAllByClienteIdIn omitía)
        presupuestoRepository.deleteAllByUserCode(code);
        if (!clienteIds.isEmpty()) {
            presupuestoRepository.deleteAllByClienteIdIn(clienteIds);
        }

        // 4. Clientes (hard-delete)
        clienteRepository.deleteByUserCode(code);

        // 5. Empresas — limpiar logos en Cloudinary antes del hard-delete
        List<Empresa> empresas = empresaRepository.findByUserCode(code);
        for (Empresa e : empresas) {
            String logoUrl = e.getLogoUrl();
            if (logoUrl == null || logoUrl.isBlank()) continue;
            try {
                String publicId = cloudinaryService.extractPublicId(logoUrl);
                if (publicId.startsWith("metro/logos/" + code + "_")) {
                    cloudinaryService.delete(logoUrl);
                }
            } catch (Exception ex) {
                // URL inválida o no-Cloudinary (ej: /api/uploads/...) — ignorar, continuar con el delete
            }
        }
        empresaRepository.deleteByUserCode(code);

        // 6. TareasPersonalizadas y CalculoMateriales
        tareaPersonalizadaRepository.deleteByUserCode(code);
        calculoMaterialRepository.deleteByUserCode(code);

        // 7. Resetear AccessCode al estado libre (conservar el slot)
        AccessCode ac = accessCodeRepository.findByCodeIgnoreCase(norm(code));
        if (ac != null) {
            ac.setEmail(null);
            ac.setTelefono(null);
            ac.setProvincia(null);
            ac.setFechaRegistro(null);
            ac.setFechaVencimiento(null);
            ac.setDisabled(false);
            accessCodeRepository.save(ac);
        }
    }

    private String resolveCountryForRegistration(String existingCountry, String requestedCountry) {
        String normalizedExistingCountry = CountryCatalog.displayName(existingCountry);
        String normalizedRequestedCountry = CountryCatalog.displayName(requestedCountry);

        if (normalizedExistingCountry != null && !normalizedExistingCountry.isBlank()) {
            if (normalizedRequestedCountry != null
                    && !normalizedRequestedCountry.isBlank()
                    && !normalizedExistingCountry.equals(normalizedRequestedCountry)) {
                throw new IllegalArgumentException(
                        "El pais seleccionado no coincide con el pais del codigo. Este codigo pertenece a "
                                + normalizedExistingCountry + ".");
            }
            return normalizedExistingCountry;
        }

        return normalizedRequestedCountry;
    }

    private String normalizeEmail(String email) {
        if (email == null) {
            return null;
        }

        String normalized = email.trim().toLowerCase();
        return normalized.isBlank() ? null : normalized;
    }

    // ── Session management ──────────────────────────────────────────────────

    /** Valida el código y crea o refresca una sesión para el dispositivo dado.
     *  Lanza IllegalStateException (→ 409) si ya hay MAX_DEVICES sesiones activas
     *  de otros dispositivos. */
    @Transactional
    public String loginWithDevice(String code, String deviceId) {
        String normCode = norm(code);
        String effectiveDeviceId = (deviceId == null || deviceId.isBlank())
                ? "unknown-" + UUID.randomUUID()
                : deviceId;

        AccessCode ac = accessCodeRepository.findByCodeIgnoreCase(normCode);
        // Usar el código exacto almacenado en DB para queries de sesión (evita mismatch de mayúsculas)
        String codeKey = (ac != null) ? ac.getCode() : normCode;

        Instant now = Instant.now();
        Instant cutoff = now.minusSeconds(SESSION_TIMEOUT_MINUTES * 60L);

        // Reusar sesión del mismo dispositivo si ya existe y no fue kicked
        Optional<UserSession> existing = userSessionRepository
                .findByAccessCodeCodeAndDeviceId(codeKey, effectiveDeviceId);
        if (existing.isPresent()) {
            UserSession session = existing.get();
            if (!session.isKicked()) {
                session.setLastHeartbeat(now);
                userSessionRepository.save(session);
                return session.getId();
            }
            // Sesión kicked — borrar registro stale y crear uno nuevo
            userSessionRepository.delete(session);
        }

        // Contar sesiones activas de otros dispositivos
        int limit = (ac != null && ac.getMaxDevices() != null) ? ac.getMaxDevices() : MAX_DEVICES;
        int active = userSessionRepository.countByAccessCodeCodeAndLastHeartbeatAfterAndKickedFalse(codeKey, cutoff);
        if (active >= limit) {
            throw new IllegalStateException(
                    "Límite de " + limit + " dispositivos activos alcanzado. " +
                    "Cerrá sesión en otro dispositivo para continuar.");
        }

        UserSession session = new UserSession();
        session.setId(UUID.randomUUID().toString());
        session.setAccessCode(ac);
        session.setDeviceId(effectiveDeviceId);
        session.setLastHeartbeat(now);
        session.setCreatedAt(now);
        userSessionRepository.save(session);
        return session.getId();
    }

    /** Actualiza el heartbeat. Retorna: 1=activo, -1=kicked por admin, 0=no encontrado/expirado. */
    @Transactional
    public int checkAndUpdateHeartbeat(String sessionToken) {
        int updated = userSessionRepository.touchHeartbeat(sessionToken, Instant.now());
        if (updated > 0) return 1;
        if (userSessionRepository.existsKickedById(sessionToken)) return -1;
        return 0;
    }

    /** Elimina la sesión (logout explícito). */
    @Transactional
    public void terminateSession(String sessionToken) {
        userSessionRepository.deleteById(sessionToken);
    }

    /** Cantidad de sesiones activas para un código (ventana de SESSION_TIMEOUT_MINUTES). */
    public int getActiveSessionCount(String code) {
        AccessCode ac = accessCodeRepository.findByCodeIgnoreCase(norm(code));
        if (ac == null) return 0;
        Instant cutoff = Instant.now().minusSeconds(SESSION_TIMEOUT_MINUTES * 60L);
        return userSessionRepository.countByAccessCodeCodeAndLastHeartbeatAfterAndKickedFalse(ac.getCode(), cutoff);
    }

    @Transactional
    public void saveLastPresupuesto(String userCode, Long id) {
        AccessCode ac = accessCodeRepository.findByCode(userCode);
        if (ac != null) ac.setLastPresupuestoId(id);
    }

    public Long getLastPresupuesto(String userCode) {
        AccessCode ac = accessCodeRepository.findByCode(userCode);
        return ac != null ? ac.getLastPresupuestoId() : null;
    }

    /** Marca como kicked todas las sesiones de un código (soft-delete para que el cliente lo detecte). */
    @Transactional
    public void terminateAllSessions(String code) {
        AccessCode ac = accessCodeRepository.findByCodeIgnoreCase(norm(code));
        if (ac == null) return;
        userSessionRepository.kickByAccessCodeCode(ac.getCode());
    }

    /** Borra físicamente sesiones con lastHeartbeat anterior al TTL (limpieza periódica). */
    @Transactional
    public void cleanStaleSessions() {
        Instant cutoff = Instant.now().minusSeconds(24 * 60 * 60L);
        userSessionRepository.deleteStaleSessionsBefore(cutoff);
        Instant kickedCutoff = Instant.now().minusSeconds(2 * 60 * 60L);
        userSessionRepository.deleteKickedSessionsBefore(kickedCutoff);
    }

    private void validateCodeFormat(String code) {
        if (code == null) {
            throw new IllegalArgumentException("El codigo es obligatorio");
        }

        String normalizedCode = code.trim().toUpperCase();
        if (!normalizedCode.matches("^[A-Z0-9]{5,7}$")) {
            throw new IllegalArgumentException(
                    "El codigo debe tener solo letras y numeros: 5 caracteres (3 meses), 6 caracteres (6 meses) o 7 caracteres (12 meses)");
        }

        int len = normalizedCode.length();
        if (len != 5 && len != 6 && len != 7) {
            throw new IllegalArgumentException(
                    "El codigo debe tener 5 caracteres (3 meses), 6 caracteres (6 meses) o 7 caracteres (12 meses)");
        }
    }

    // ── Provisión de acceso post-pago ──────────────────────────────────────────

    @Transactional
    public String provisionAccessCode(
            String payerEmail,
            String payerPhone,
            String countryCode,
            String province,
            int planMonths,
            String sourceCode
    ) {
        String normEmail = normalizeEmail(payerEmail);
        AccessCode existing = normEmail != null ? accessCodeRepository.findByEmail(normEmail) : null;

        // CASO 1 — email coincide + código regular → renovar in-place
        // No se genera código nuevo: si se devolviera un código nuevo vía GET /api/payment/order
        // un tercero que pague con el email ajeno podría obtener el código y tomar control de la
        // cuenta (account takeover). El usuario legítimo ya tiene su código en localStorage.
        // El caché se evicta explícitamente porque provisionAccessCode busca por email (entidad B)
        // mientras getCode() tiene cacheada la entidad A buscada por código → sin evict, A queda
        // con fechaVencimiento vieja → app bloqueada tras el pago.
        if (existing != null && !existing.isLegacy()) {
            LocalDate base = existing.getFechaVencimiento() != null
                    && existing.getFechaVencimiento().isAfter(LocalDate.now())
                    ? existing.getFechaVencimiento() : LocalDate.now();
            evictAccessCode(existing.getCode());
            existing.setFechaVencimiento(base.plusMonths(planMonths));
            accessCodeRepository.save(existing);
            adminSseService.broadcast("code-paid",
                    Map.of("pais", existing.getPais() != null ? existing.getPais() : ""));
            return null;
        }

        // CASO 2 — email coincide + código legacy → migrar a código nuevo
        if (existing != null && existing.isLegacy()) {
            LocalDate base2 = existing.getFechaVencimiento() != null
                    && existing.getFechaVencimiento().isAfter(LocalDate.now())
                    ? existing.getFechaVencimiento() : LocalDate.now();
            return migrateToNewCode(existing, normEmail, payerPhone, countryCode, province, planMonths, base2);
        }

        // CASO 3 — email no coincide pero sourceCode proporcionado (legacy o regular con email distinto)
        // Solo migrar si el código fuente está vencido O vence en los próximos 7 días (ventana del banner).
        // Protege contra IDOR: códigos con vigencia mayor a 7 días no son migrables automáticamente.
        if (sourceCode != null && !sourceCode.isBlank()) {
            AccessCode source = accessCodeRepository.findByCodeIgnoreCase(norm(sourceCode));
            if (source != null && source.getEmail() != null
                    && source.getFechaVencimiento() != null
                    && !source.getFechaVencimiento().isAfter(LocalDate.now().plusDays(7))) {
                return migrateToNewCode(source, normEmail, payerPhone, countryCode, province, planMonths, LocalDate.now());
            }
        }

        // CASO 4 — email no existe en DB → crear código nuevo
        String newCode = generateUniquePaymentCode(planMonths);
        AccessCode ac = new AccessCode();
        ac.setCode(newCode);
        ac.setEmail(normEmail);
        ac.setTelefono(payerPhone);
        ac.setPais(CountryCatalog.displayName(countryCode));
        ac.setProvincia(province);
        ac.setFechaRegistro(LocalDate.now());
        ac.setFechaVencimiento(LocalDate.now().plusMonths(planMonths));
        accessCodeRepository.save(ac);
        adminSseService.broadcast("code-paid",
                Map.of("pais", ac.getPais() != null ? ac.getPais() : ""));
        return newCode;
    }

    private String migrateToNewCode(
            AccessCode source, String newEmail, String phone,
            String countryCode, String province, int planMonths, LocalDate baseDate) {

        String newCodeStr = generateUniquePaymentCode(planMonths);
        String normSource = norm(source.getCode());

        empresaRepository.updateUserCode(normSource, newCodeStr);
        clienteRepository.updateUserCode(normSource, newCodeStr);
        presupuestoRepository.updateUserCode(normSource, newCodeStr);
        tareaPersonalizadaRepository.updateUserCode(normSource, newCodeStr);
        userTareaRepository.updateUserCode(normSource, newCodeStr);
        calculoMaterialRepository.updateUserCode(normSource, newCodeStr);
        ajustePrecioListaRepository.updateUserCode(normSource, newCodeStr);
        ajustePrecioPersonalizadaRepository.updateUserCode(normSource, newCodeStr);

        source.setEmail(null);
        accessCodeRepository.saveAndFlush(source);

        AccessCode newAc = new AccessCode();
        newAc.setCode(newCodeStr);
        newAc.setEmail(newEmail);
        newAc.setTelefono(phone);
        newAc.setPais(CountryCatalog.displayName(countryCode));
        newAc.setProvincia(province);
        newAc.setSelectedEmpresaId(source.getSelectedEmpresaId());
        newAc.setSelectedClienteId(source.getSelectedClienteId());
        newAc.setMaxDevices(source.getMaxDevices());
        newAc.setFechaRegistro(LocalDate.now());
        newAc.setFechaVencimiento(baseDate.plusMonths(planMonths));
        accessCodeRepository.save(newAc);

        userSessionRepository.deleteByAccessCodeCode(normSource);
        evictAccessCode(normSource);
        accessCodeRepository.delete(source);
        legacyCodeRepository.findByCode(normSource)
                .ifPresent(lc -> { lc.setClaimed(true); lc.setMigrated(true); legacyCodeRepository.save(lc); });

        adminSseService.broadcast("code-paid",
                Map.of("pais", newAc.getPais() != null ? newAc.getPais() : ""));
        return newCodeStr;
    }

    private String generateUniquePaymentCode(int planMonths) {
        int length = planMonths <= 3 ? 5 : planMonths <= 6 ? 6 : 7;
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        while (true) {
            StringBuilder sb = new StringBuilder(length);
            for (int i = 0; i < length; i++)
                sb.append(alphabet.charAt(SECURE_RNG.nextInt(alphabet.length())));
            if (accessCodeRepository.findByCode(sb.toString()) == null) return sb.toString();
        }
    }

    @Transactional
    public void forceMigrate(String sourceCode, String destCode) {
        String normSource = norm(sourceCode);
        String normDest   = norm(destCode);

        AccessCode source = accessCodeRepository.findByCodeIgnoreCase(normSource);
        if (source == null) throw new IllegalArgumentException("Código fuente no existe: " + normSource);
        if (source.getEmail() == null) throw new IllegalArgumentException("Código fuente no tiene email asociado.");

        AccessCode dest = accessCodeRepository.findByCodeIgnoreCase(normDest);
        if (dest == null) throw new IllegalArgumentException("Código destino no existe: " + normDest);

        String emailToTransfer = source.getEmail();

        empresaRepository.updateUserCode(normSource, normDest);
        clienteRepository.updateUserCode(normSource, normDest);
        presupuestoRepository.updateUserCode(normSource, normDest);
        tareaPersonalizadaRepository.updateUserCode(normSource, normDest);
        userTareaRepository.updateUserCode(normSource, normDest);
        calculoMaterialRepository.updateUserCode(normSource, normDest);
        ajustePrecioListaRepository.updateUserCode(normSource, normDest);
        ajustePrecioPersonalizadaRepository.updateUserCode(normSource, normDest);

        source.setEmail(null);
        accessCodeRepository.saveAndFlush(source);

        dest.setEmail(emailToTransfer);
        dest.setSelectedEmpresaId(source.getSelectedEmpresaId());
        dest.setSelectedClienteId(source.getSelectedClienteId());
        dest.setMaxDevices(source.getMaxDevices());
        accessCodeRepository.save(dest);

        userSessionRepository.deleteByAccessCodeCode(normSource);
        accessCodeRepository.delete(source);
    }
}
