package com.example.bdMetro.payments.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.bdMetro.entity.EmpresaVerificacion;
import com.example.bdMetro.payments.config.MercadoPagoProperties;
import com.example.bdMetro.payments.dto.CreateVerificacionMpRequest;
import com.example.bdMetro.payments.dto.VerificacionPaymentResponse;
import com.example.bdMetro.payments.dto.VerificacionPaymentStatusResponse;
import com.example.bdMetro.payments.entity.VerificacionPaymentOrder;
import com.example.bdMetro.payments.repository.VerificacionPaymentOrderRepository;
import com.example.bdMetro.services.EmpresaVerificacionService;
import com.fasterxml.jackson.databind.JsonNode;

@Service
public class VerificacionMpPaymentService {

    private static final Logger log = LoggerFactory.getLogger(VerificacionMpPaymentService.class);
    private static final String STATUS_PENDING  = "PENDING";
    private static final String STATUS_PAID     = "PAID";
    private static final String STATUS_REJECTED = "REJECTED";
    private static final String PROVIDER = "MERCADOPAGO";

    private final VerificacionPaymentOrderRepository orderRepository;
    private final EmpresaVerificacionService empresaVerificacionService;
    private final MercadoPagoProperties mercadoPagoProperties;
    private final MercadoPagoClient mercadoPagoClient;
    private final MercadoPagoWebhookSignatureService webhookSignatureService;
    private final FxRateService fxRateService;
    private final String appBaseUrl;

    public VerificacionMpPaymentService(
            VerificacionPaymentOrderRepository orderRepository,
            EmpresaVerificacionService empresaVerificacionService,
            MercadoPagoProperties mercadoPagoProperties,
            MercadoPagoClient mercadoPagoClient,
            MercadoPagoWebhookSignatureService webhookSignatureService,
            FxRateService fxRateService,
            @Value("${app.base-url:http://localhost:8080}") String appBaseUrl
    ) {
        this.orderRepository = orderRepository;
        this.empresaVerificacionService = empresaVerificacionService;
        this.mercadoPagoProperties = mercadoPagoProperties;
        this.mercadoPagoClient = mercadoPagoClient;
        this.webhookSignatureService = webhookSignatureService;
        this.fxRateService = fxRateService;
        this.appBaseUrl = appBaseUrl;
    }

    @Transactional
    public VerificacionPaymentResponse createCheckout(CreateVerificacionMpRequest request, String userCode) {
        requireMercadoPagoEnabled();
        empresaVerificacionService.validarEmpresaParaPago(request.empresaId(), userCode);

        String countryCode = empresaVerificacionService.resolveCountryForUser(userCode);
        BigDecimal amountUsd = empresaVerificacionService.getPrecioUsd(request.planMonths(), countryCode);
        BigDecimal exchangeRate = fxRateService.getRate("ARS");
        BigDecimal amountArs = amountUsd.multiply(exchangeRate).setScale(2, RoundingMode.HALF_UP);

        String externalId = "VER-" + UUID.randomUUID();
        String callbackUrl = resolveCallbackUrl(request.callbackUrl());
        String notificationUrl = appBaseUrl + "/api/payments/verificacion/mercadopago/webhook";
        String successUrl = buildSuccessUrl(callbackUrl, externalId);

        VerificacionPaymentOrder order = new VerificacionPaymentOrder();
        order.setExternalId(externalId);
        order.setEmpresaId(request.empresaId());
        order.setUserCode(userCode);
        order.setProvider(PROVIDER);
        order.setStatus(STATUS_PENDING);
        order.setStatusDetail("Orden creada localmente");
        order.setCountryCode(countryCode);
        order.setCurrencyCode("ARS");
        order.setPlanMonths(request.planMonths());
        order.setAmountUsd(amountUsd);
        order.setExchangeRateApplied(exchangeRate);
        order.setAmount(amountArs);
        order.setPayerName(request.payerName() != null ? request.payerName().trim() : "");
        order.setPayerEmail(request.payerEmail() != null ? request.payerEmail().trim().toLowerCase(Locale.ROOT) : "");
        order.setPayerPhone(request.payerPhone() != null ? request.payerPhone().trim() : null);
        order.setPayerDocument(request.payerDocument() != null ? request.payerDocument().replaceAll("[^A-Za-z0-9]", "") : null);
        order.setNotificationUrl(notificationUrl);
        orderRepository.save(order);

        JsonNode preference = mercadoPagoClient.createPreference(buildPreferencePayload(order, successUrl, callbackUrl));
        order.setProviderPaymentId(text(preference, "id"));
        order.setRedirectUrl(resolveInitPoint(preference, callbackUrl));
        order.setStatusDetail("Preferencia Mercado Pago creada");
        orderRepository.save(order);

        return toResponse(order);
    }

    @Transactional
    public VerificacionPaymentStatusResponse getOrderStatus(String externalId, String paymentId) {
        VerificacionPaymentOrder order = orderRepository.findByExternalId(externalId)
                .orElseThrow(() -> new IllegalArgumentException("No existe la orden " + externalId));

        if (isFinalStatus(order.getStatus())) {
            return toStatusResponse(order);
        }

        // Prefer the already-stored numeric payment ID; accept client-supplied only as fallback
        String pidToQuery = isNumeric(order.getProviderPaymentId())
                ? order.getProviderPaymentId()
                : (isNumeric(paymentId) ? paymentId : null);

        if (pidToQuery != null) {
            JsonNode payment = mercadoPagoClient.getPayment(pidToQuery);
            // Validate before trusting: prevents binding a foreign payment to this order
            validatePaymentMatchesOrder(order, payment);
            applyMpState(order, payment, payment.toString());
            orderRepository.save(order);
        }

        return toStatusResponse(order);
    }

    @Transactional
    public void processMercadoPagoWebhook(String xSignature, String xRequestId,
                                           String dataId, String type, String rawBody) {
        requireMercadoPagoEnabled();

        if (!"payment".equalsIgnoreCase(type) || dataId == null || dataId.isBlank()) {
            return;
        }

        if (!webhookSignatureService.isValid(xSignature, xRequestId, dataId)) {
            throw new IllegalArgumentException("Firma del webhook Mercado Pago no válida");
        }

        JsonNode payment = mercadoPagoClient.getPayment(dataId);
        String externalReference = text(payment, "external_reference");
        if (externalReference == null || !externalReference.startsWith("VER-")) {
            return;
        }

        VerificacionPaymentOrder order = orderRepository.findByExternalId(externalReference)
                .orElseThrow(() -> new IllegalArgumentException("No existe la orden " + externalReference));

        validatePaymentMatchesOrder(order, payment);
        applyMpState(order, payment, rawBody != null && !rawBody.isBlank() ? rawBody : payment.toString());
        orderRepository.save(order);
    }

    private void validatePaymentMatchesOrder(VerificacionPaymentOrder order, JsonNode payment) {
        String extRef = text(payment, "external_reference");
        if (!order.getExternalId().equals(extRef)) {
            log.warn("[VERIF-MP] external_reference mismatch | expected={} got={}", order.getExternalId(), extRef);
            throw new IllegalArgumentException("El pago no corresponde a esta orden");
        }
        String currencyId = text(payment, "currency_id");
        if (currencyId != null && !order.getCurrencyCode().equalsIgnoreCase(currencyId)) {
            log.warn("[VERIF-MP] currency mismatch | expected={} got={}", order.getCurrencyCode(), currencyId);
            throw new IllegalArgumentException("El pago no corresponde a esta orden");
        }
        JsonNode amountNode = payment.get("transaction_amount");
        if (amountNode != null && !amountNode.isNull()) {
            BigDecimal paid     = amountNode.decimalValue().setScale(2, RoundingMode.HALF_UP);
            BigDecimal expected = order.getAmount().setScale(2, RoundingMode.HALF_UP);
            if (paid.compareTo(expected) != 0) {
                log.warn("[VERIF-MP] amount mismatch | expected={} got={}", expected, paid);
                throw new IllegalArgumentException("El pago no corresponde a esta orden");
            }
        }
    }

    private void applyMpState(VerificacionPaymentOrder order, JsonNode payment, String rawPayload) {
        String paymentId = text(payment, "id");
        if (paymentId != null) {
            order.setProviderPaymentId(paymentId);
        }

        String mpStatus = text(payment, "status");
        order.setStatus(mapMpStatus(mpStatus));
        order.setStatusDetail(firstNonBlank(text(payment, "status_detail"), mpStatus, "Actualizado por Mercado Pago"));

        if (rawPayload != null) {
            order.setRawProviderPayload(rawPayload);
        }

        if (STATUS_PAID.equals(order.getStatus())) {
            activarVerificacion(order);
            if (order.getPaidAt() == null) {
                order.setPaidAt(LocalDateTime.now());
            }
        }
    }

    private void activarVerificacion(VerificacionPaymentOrder order) {
        if (order.getEmpresaVerificacionId() != null) return;
        try {
            EmpresaVerificacion ev = empresaVerificacionService.iniciarVerificacionOnline(
                    order.getEmpresaId(), order.getPlanMonths(), order.getUserCode(),
                    PROVIDER, order.getCountryCode());
            order.setEmpresaVerificacionId(ev.getId());
            log.info("[VERIF-MP] Verificacion activada | empresaId={} | evId={}", order.getEmpresaId(), ev.getId());
        } catch (Exception e) {
            log.error("[VERIF-MP] Error activando verificacion | empresaId={}: {}", order.getEmpresaId(), e.getMessage(), e);
        }
    }

    private Map<String, Object> buildPreferencePayload(VerificacionPaymentOrder order,
                                                        String successUrl, String callbackUrl) {
        String failureUrl = firstNonBlank(mercadoPagoProperties.getFailureUrl(), callbackUrl);
        String pendingUrl = firstNonBlank(mercadoPagoProperties.getPendingUrl(), callbackUrl);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("items", List.of(Map.of(
                "id", "verificacion-" + order.getPlanMonths(),
                "title", "Verificacion Metro " + order.getPlanMonths() + " meses",
                "description", "Verificacion empresa en MetroApp",
                "quantity", 1,
                "currency_id", "ARS",
                "unit_price", order.getAmount()
        )));
        payload.put("payer", Map.of(
                "name", order.getPayerName(),
                "email", order.getPayerEmail()
        ));
        payload.put("external_reference", order.getExternalId());
        payload.put("notification_url", order.getNotificationUrl());
        payload.put("back_urls", Map.of(
                "success", successUrl,
                "failure", failureUrl != null ? failureUrl : callbackUrl,
                "pending", pendingUrl != null ? pendingUrl : callbackUrl
        ));
        if (successUrl != null && !successUrl.contains("localhost") && !successUrl.contains("127.0.0.1")) {
            payload.put("auto_return", "approved");
        }
        return payload;
    }

    private String buildSuccessUrl(String callbackUrl, String externalId) {
        if (callbackUrl == null || callbackUrl.isBlank()) return null;
        String sep = callbackUrl.contains("?") ? "&" : "?";
        return callbackUrl + sep + "verif_ext=" + externalId;
    }

    private String resolveCallbackUrl(String callbackUrl) {
        // Always use the server-configured URL to prevent open redirect attacks.
        // The client-supplied callbackUrl is intentionally ignored.
        return appBaseUrl + "/payment-result";
    }

    private String resolveInitPoint(JsonNode preference, String callbackUrl) {
        String sandboxPoint = text(preference, "sandbox_init_point");
        String initPoint    = text(preference, "init_point");

        boolean isLocal = callbackUrl != null &&
                (callbackUrl.contains("localhost") || callbackUrl.contains("127.0.0.1"));
        boolean useSandbox = isLocal || mercadoPagoProperties.isSandbox();

        if (useSandbox && sandboxPoint != null && !sandboxPoint.isBlank()) {
            return sandboxPoint;
        }
        if (initPoint != null && !initPoint.isBlank()) return initPoint;
        if (sandboxPoint != null && !sandboxPoint.isBlank()) return sandboxPoint;
        throw new IllegalStateException("Mercado Pago no devolvio URL de checkout");
    }

    private String mapMpStatus(String status) {
        if (status == null) return STATUS_PENDING;
        return switch (status.toLowerCase(Locale.ROOT)) {
            case "approved" -> STATUS_PAID;
            case "rejected", "cancelled", "cancelled_by_user", "refunded", "charged_back" -> STATUS_REJECTED;
            default -> STATUS_PENDING;
        };
    }

    private boolean isFinalStatus(String status) {
        return STATUS_PAID.equals(status) || STATUS_REJECTED.equals(status);
    }

    private boolean isNumeric(String value) {
        return value != null && value.matches("\\d+");
    }

    private void requireMercadoPagoEnabled() {
        if (!mercadoPagoProperties.isEnabled()) {
            throw new IllegalStateException("Mercado Pago no esta habilitado");
        }
    }

    private String text(JsonNode root, String field) {
        JsonNode node = root.get(field);
        return node == null || node.isNull() ? null : node.asText();
    }

    private String firstNonBlank(String... values) {
        for (String v : values) if (v != null && !v.isBlank()) return v.trim();
        return null;
    }

    private VerificacionPaymentResponse toResponse(VerificacionPaymentOrder o) {
        return new VerificacionPaymentResponse(o.getExternalId(), o.getStatus(),
                o.getRedirectUrl(), null, o.getCountryCode(), o.getCurrencyCode(),
                o.getPlanMonths(), o.getAmount(), o.getAmountUsd());
    }

    private VerificacionPaymentStatusResponse toStatusResponse(VerificacionPaymentOrder o) {
        return new VerificacionPaymentStatusResponse(o.getExternalId(), o.getProvider(),
                o.getStatus(), o.getStatusDetail(), o.getEmpresaVerificacionId(), o.getPaidAt());
    }
}
