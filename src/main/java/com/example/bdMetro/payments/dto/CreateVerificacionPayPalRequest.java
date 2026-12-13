package com.example.bdMetro.payments.dto;

public record CreateVerificacionPayPalRequest(
        Long empresaId,
        Integer planMonths,
        String payerName,
        String payerEmail,
        String payerPhone,
        String countryCode,
        String callbackUrl
) {}
