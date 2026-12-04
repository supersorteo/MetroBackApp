package com.example.bdMetro.repository;

import com.example.bdMetro.entity.AjustePrecioMaterialAdmin;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AjustePrecioMaterialAdminRepository extends JpaRepository<AjustePrecioMaterialAdmin, Long> {
    Optional<AjustePrecioMaterialAdmin> findByPaisIgnoreCase(String pais);
}
