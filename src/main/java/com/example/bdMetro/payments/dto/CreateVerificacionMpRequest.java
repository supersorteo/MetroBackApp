package com.example.bdMetro.payments.dto;

public record CreateVerificacionMpRequest(
        Long empresaId,
        Integer planMonths,
        String payerName,
        String payerEmail,
        String payerPhone,
        String payerDocument,
        String countryCode,
        String callbackUrl
) {}
