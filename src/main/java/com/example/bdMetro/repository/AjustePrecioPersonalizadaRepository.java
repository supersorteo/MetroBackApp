package com.example.bdMetro.repository;

import com.example.bdMetro.entity.AjustePrecioPersonalizada;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AjustePrecioPersonalizadaRepository extends JpaRepository<AjustePrecioPersonalizada, Long> {
    Optional<AjustePrecioPersonalizada> findByUserCode(String userCode);

    @Modifying
    @Query("UPDATE AjustePrecioPersonalizada a SET a.userCode = :newCode WHERE LOWER(a.userCode) = LOWER(:oldCode)")
    void updateUserCode(@Param("oldCode") String oldCode, @Param("newCode") String newCode);
}
