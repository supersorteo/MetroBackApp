package com.example.bdMetro.payments.repository;

import com.example.bdMetro.payments.entity.VerificacionPaymentOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface VerificacionPaymentOrderRepository extends JpaRepository<VerificacionPaymentOrder, Long> {
    Optional<VerificacionPaymentOrder> findByExternalId(String externalId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from VerificacionPaymentOrder o where o.externalId = :externalId")
    Optional<VerificacionPaymentOrder> findByExternalIdForUpdate(@Param("externalId") String externalId);
}
