package com.example.bdMetro.payments.dto;

import java.math.BigDecimal;

public record VerificacionPaymentResponse(
        String externalId,
        String status,
        String redirectUrl,
        String approvalUrl,
        String countryCode,
        String currencyCode,
        Integer planMonths,
        BigDecimal amount,
        BigDecimal amountUsd
) {}
