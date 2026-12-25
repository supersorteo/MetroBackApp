package com.example.bdMetro.repository;

import com.example.bdMetro.entity.PdfMensual;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Optional;

public interface PdfMensualRepository extends JpaRepository<PdfMensual, String> {

    interface Meta {
        String getPais();
        Integer getMes();
        Integer getAnio();
        String getNombreArchivo();
        Long getTamano();
        LocalDateTime getActualizadoEn();
    }

    Optional<Meta> findMetaByPais(String pais);
}
