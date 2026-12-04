package com.example.bdMetro.repository;

import com.example.bdMetro.entity.AjustePrecioMaterialAdminHistorial;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AjustePrecioMaterialAdminHistorialRepository extends JpaRepository<AjustePrecioMaterialAdminHistorial, Long> {
    List<AjustePrecioMaterialAdminHistorial> findByPaisIgnoreCaseOrderByCreatedAtDesc(String pais);
}
