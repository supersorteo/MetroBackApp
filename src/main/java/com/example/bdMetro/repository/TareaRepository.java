package com.example.bdMetro.repository;

import com.example.bdMetro.entity.Tarea;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public interface TareaRepository extends JpaRepository<Tarea, Long> {

    List<Tarea> findByPais(String pais);
    List<Tarea> findByPaisIgnoreCase(String pais);
    long countByPais(String pais);

    @Transactional
    void deleteByPais(String pais);
}
