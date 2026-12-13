package com.example.bdMetro.payments.repository;

import com.example.bdMetro.payments.entity.VerificacionPaymentOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface VerificacionPaymentOrderRepository extends JpaRepository<VerificacionPaymentOrder, Long> {
    Optional<VerificacionPaymentOrder> findByExternalId(String externalId);
}
