package com.example.bdMetro.repository;

import com.example.bdMetro.entity.EmpresaVerificacion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EmpresaVerificacionRepository extends JpaRepository<EmpresaVerificacion, Long> {

    Optional<EmpresaVerificacion> findTopByEmpresaIdOrderByCreatedAtDesc(Long empresaId);

    List<EmpresaVerificacion> findByStatus(String status);

    List<EmpresaVerificacion> findByEmpresaId(Long empresaId);

    List<EmpresaVerificacion> findByEmpresaIdIn(List<Long> empresaIds);

    List<EmpresaVerificacion> findAllByOrderByCreatedAtDesc();
}
