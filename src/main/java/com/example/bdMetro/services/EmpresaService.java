package com.example.bdMetro.services;

import com.example.bdMetro.entity.Empresa;
import com.example.bdMetro.repository.EmpresaRepository;
import com.example.bdMetro.repository.EmpresaVerificacionRepository;
import com.example.bdMetro.repository.PresupuestoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.List;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class EmpresaService {
    @Autowired
    private EmpresaRepository empresaRepository;

    @Autowired
    private PresupuestoRepository presupuestoRepository;

    @Autowired
    private EmpresaVerificacionRepository empresaVerificacionRepository;

    @Autowired
    private MembershipLimitService membershipLimitService;

    private String generateSlug(String name) {
        String normalized = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        String slug = normalized.toLowerCase()
                .replaceAll("[^a-z0-9\\s-]", "")
                .trim()
                .replaceAll("\\s+", "-")
                .replaceAll("-+", "-");
        if (!empresaRepository.existsBySlug(slug)) return slug;
        int i = 2;
        while (empresaRepository.existsBySlug(slug + "-" + i)) i++;
        return slug + "-" + i;
    }

    public List<Empresa> getEmpresasByUserCode(String userCode) {  // Plural y List
        return empresaRepository.findByUserCode(userCode);
    }


    public Optional<Empresa> getEmpresaById(Long id) {
        return empresaRepository.findById(id);
    }

    public Optional<Empresa> getEmpresaBySlug(String slug) {
        return empresaRepository.findBySlug(slug);
    }

    public List<Empresa> getAllEmpresas() {
        return empresaRepository.findAll();
    }

    /*
    public Empresa saveEmpresa(Empresa empresa) {
        return empresaRepository.save(empresa);
    }*/


    /*
    public Empresa saveEmpresa(Empresa empresa) {
        if (empresa.getUserCode() == null || empresa.getUserCode().isEmpty()) {
            throw new IllegalArgumentException("El userCode es requerido para guardar la empresa");
        }
        Empresa existingEmpresa = empresaRepository.findByUserCodeAndIdNot(empresa.getUserCode(), -1L);
        if (existingEmpresa != null) {
            throw new IllegalArgumentException("Ya existe una empresa registrada con el userCode '" + empresa.getUserCode() + "'");
        }
        return empresaRepository.save(empresa);
    }*/



    /*
    public Empresa saveEmpresa(Empresa empresa) {
        if (empresa.getUserCode() == null || empresa.getUserCode().isEmpty()) {
            throw new IllegalArgumentException("El userCode es requerido para guardar la empresa");
        }
        return empresaRepository.save(empresa);
    }*/

    @Transactional
    public Empresa saveEmpresa(Empresa empresa) {
        if (empresa.getName() == null || empresa.getName().trim().isEmpty()) {
            throw new IllegalArgumentException("El nombre de la empresa es obligatorio");
        }
        if (empresa.getUserCode() == null || empresa.getUserCode().trim().isEmpty()) {
            throw new IllegalArgumentException("El userCode es obligatorio");
        }
        long currentCount = empresaRepository.countByUserCode(empresa.getUserCode().trim());
        int maxAllowed = membershipLimitService.resolveEmpresaLimit(empresa.getUserCode().trim());
        if (currentCount >= maxAllowed) {
            throw new IllegalArgumentException("Tu plan permite crear hasta " + maxAllowed + " empresa(s).");
        }
        // --- CODIGO ANTERIOR validacion archivo local (volumen Railway) ---
        // if (empresa.getLogoUrl() != null && !empresa.getLogoUrl().isEmpty()) {
        //     Path filePath = Paths.get(getUploadDir() + empresa.getLogoUrl().substring(empresa.getLogoUrl().lastIndexOf("/") + 1));
        //     if (!Files.exists(filePath)) {
        //         throw new IllegalArgumentException("La imagen especificada no existe en el servidor");
        //     }
        // }
        if (empresa.getSlug() == null || empresa.getSlug().isBlank()) {
            empresa.setSlug(generateSlug(empresa.getName().trim()));
        }
        return empresaRepository.save(empresa);
    }

    @Transactional
    public Empresa updateEmpresa(Long id, Empresa empresaDetails) {
        Empresa empresa = empresaRepository.findById(id).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        empresa.setName(empresaDetails.getName());
        empresa.setPhone(empresaDetails.getPhone());
        empresa.setEmail(empresaDetails.getEmail());
        empresa.setDescription(empresaDetails.getDescription());
        empresa.setLogoUrl(empresaDetails.getLogoUrl());
        empresa.setUserCode(empresaDetails.getUserCode());
        empresa.setWebsite(empresaDetails.getWebsite());
        empresa.setTiktok(empresaDetails.getTiktok());
        empresa.setInstagram(empresaDetails.getInstagram());
        empresa.setFacebook(empresaDetails.getFacebook());
        empresa.setCuilCuit(empresaDetails.getCuilCuit());
        empresa.setPrimaryColor(empresaDetails.getPrimaryColor());
        empresa.setSecondaryColor(empresaDetails.getSecondaryColor());
        empresa.setSecondaryColor2(empresaDetails.getSecondaryColor2());
        empresa.setTextColor(empresaDetails.getTextColor());
        empresa.setTableColor(empresaDetails.getTableColor());
        empresa.setTableTextColor(empresaDetails.getTableTextColor());
        empresa.setTableBodyColor(empresaDetails.getTableBodyColor());
        empresa.setGradientAngle(empresaDetails.getGradientAngle());
        empresa.setInfoBoxColorHex(empresaDetails.getInfoBoxColorHex());
        empresa.setInfoBoxOpacity(empresaDetails.getInfoBoxOpacity());
        // Regenerar slug si el nombre cambió y no hay slug aún
        if (empresa.getSlug() == null || empresa.getSlug().isBlank()) {
            empresa.setSlug(generateSlug(empresa.getName().trim()));
        }
        return empresaRepository.save(empresa);
    }

    /*
    public void deleteEmpresa(Long id) {
        empresaRepository.deleteById(id);
    }*/



    /*
    public void deleteEmpresa(Long id) {
        if (!empresaRepository.existsById(id)) {
            throw new RuntimeException("Empresa no encontrada");
        }
        empresaRepository.deleteById(id);
    }*/


    @Transactional
    public void deleteEmpresa(Long id) {
        Optional<Empresa> optionalEmpresa = empresaRepository.findById(id);
        if (optionalEmpresa.isEmpty()) {
            throw new RuntimeException("Empresa no encontrada");
        }
        Empresa empresa = optionalEmpresa.get();

        boolean tieneVerifActiva = empresaVerificacionRepository
                .findTopByEmpresaIdOrderByCreatedAtDesc(id)
                .filter(v -> "ACTIVE".equals(v.getStatus()))
                .isPresent();
        if (tieneVerifActiva) {
            throw new IllegalStateException(
                "\"" + empresa.getName() + "\" tiene una verificacion activa. " +
                "Cancela la verificacion antes de eliminar la empresa."
            );
        }

        int presupuestosCount = presupuestoRepository.findByEmpresaId(id).size();
        if (presupuestosCount > 0) {
            throw new IllegalStateException(
                "No se puede eliminar \"" + empresa.getName() + "\" porque tiene " +
                presupuestosCount + " presupuesto" + (presupuestosCount > 1 ? "s" : "") +
                " asociado" + (presupuestosCount > 1 ? "s" : "") + ". " +
                "Eliminá los presupuestos primero y luego podrás eliminar la empresa."
            );
        }

        // --- Cloudinary: el delete lo maneja EmpresaClienteController ---
        empresaRepository.deleteById(id);
    }

}
