package com.example.bdMetro.payments.dto;

import java.time.LocalDateTime;

public record VerificacionPaymentStatusResponse(
        String externalId,
        String provider,
        String status,
        String statusDetail,
        Long empresaVerificacionId,
        LocalDateTime paidAt
) {}
