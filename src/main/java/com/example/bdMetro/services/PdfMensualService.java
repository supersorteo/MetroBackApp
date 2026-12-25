package com.example.bdMetro.services;

import com.example.bdMetro.entity.PdfMensual;
import com.example.bdMetro.repository.PdfMensualRepository;
import com.example.bdMetro.util.CountryCatalog;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class PdfMensualService {

    public static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final String[] MESES = {"Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio",
            "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"};

    @Autowired
    private PdfMensualRepository repository;

    public static String key(String pais) {
        return CountryCatalog.normalizeCode(pais);
    }

    @Transactional
    public Map<String, Object> guardar(String pais, byte[] bytes, String nombreOriginal, Integer mes, Integer anio) {
        if (mes == null || mes < 1 || mes > 12) throw new IllegalArgumentException("El mes debe estar entre 1 y 12.");
        if (anio == null || anio < 2024 || anio > 2100) throw new IllegalArgumentException("El año no es válido.");
        if (bytes == null || bytes.length == 0) throw new IllegalArgumentException("Seleccioná un archivo PDF.");
        if (bytes.length > MAX_BYTES) throw new IllegalArgumentException("El PDF no puede superar los 5 MB.");
        if (bytes.length < 5 || !"%PDF-".equals(new String(bytes, 0, 5, StandardCharsets.US_ASCII))) {
            throw new IllegalArgumentException("El archivo no es un PDF válido.");
        }
        PdfMensual p = repository.findById(key(pais)).orElseGet(PdfMensual::new);
        p.setPais(key(pais));
        p.setMes(mes);
        p.setAnio(anio);
        p.setNombreArchivo(sanitizar(nombreOriginal));
        p.setContenido(bytes);
        p.setTamano((long) bytes.length);
        p.setActualizadoEn(LocalDateTime.now());
        repository.save(p);
        return metadatos(pais);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> metadatos(String pais) {
        Map<String, Object> out = new LinkedHashMap<>();
        Optional<PdfMensualRepository.Meta> meta = repository.findMetaByPais(key(pais));
        if (meta.isEmpty()) {
            out.put("existe", false);
            return out;
        }
        PdfMensualRepository.Meta m = meta.get();
        out.put("existe", true);
        out.put("mes", m.getMes());
        out.put("anio", m.getAnio());
        out.put("etiqueta", MESES[m.getMes() - 1] + " " + m.getAnio());
        out.put("nombreArchivo", m.getNombreArchivo());
        out.put("tamano", m.getTamano());
        out.put("actualizadoEn", m.getActualizadoEn().toString());
        return out;
    }

    @Transactional(readOnly = true)
    public Optional<PdfMensual> archivo(String pais) {
        return repository.findById(key(pais));
    }

    @Transactional
    public void borrar(String pais) {
        repository.deleteById(key(pais));
    }

    private String sanitizar(String nombre) {
        String base = nombre == null ? "" : nombre.replaceAll("[\\\\/]", "_").replaceAll("[^\\p{L}\\p{N}._ -]", "").replaceAll("\\.{2,}", ".").trim();
        if (base.isBlank()) base = "pdf-mensual.pdf";
        if (!base.toLowerCase().endsWith(".pdf")) base = base + ".pdf";
        return base.length() > 150 ? base.substring(base.length() - 150) : base;
    }
}
