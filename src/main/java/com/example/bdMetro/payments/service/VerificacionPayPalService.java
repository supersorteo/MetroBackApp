package com.example.bdMetro.payments.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.bdMetro.entity.EmpresaVerificacion;
import com.example.bdMetro.payments.config.PayPalProperties;
import com.example.bdMetro.payments.dto.CreateVerificacionPayPalRequest;
import com.example.bdMetro.payments.dto.VerificacionPaymentResponse;
import com.example.bdMetro.payments.dto.VerificacionPaymentStatusResponse;
import com.example.bdMetro.payments.entity.VerificacionPaymentOrder;
import com.example.bdMetro.payments.repository.VerificacionPaymentOrderRepository;
import com.example.bdMetro.services.EmpresaVerificacionService;
import com.fasterxml.jackson.databind.JsonNode;

@Service
public class VerificacionPayPalService {

    private static final Logger log = LoggerFactory.getLogger(VerificacionPayPalService.class);
    private static final String STATUS_PENDING  = "PENDING";
    private static final String STATUS_PAID     = "PAID";
    private static final String STATUS_REJECTED = "REJECTED";
    private static final String PROVIDER = "PAYPAL";

    private final VerificacionPaymentOrderRepository orderRepository;
    private final EmpresaVerificacionService empresaVerificacionService;
    private final PayPalProperties payPalProperties;
    private final PayPalClient payPalClient;

    public VerificacionPayPalService(
            VerificacionPaymentOrderRepository orderRepository,
            EmpresaVerificacionService empresaVerificacionService,
            PayPalProperties payPalProperties,
            PayPalClient payPalClient
    ) {
        this.orderRepository = orderRepository;
        this.empresaVerificacionService = empresaVerificacionService;
        this.payPalProperties = payPalProperties;
        this.payPalClient = payPalClient;
    }

    @Transactional
    public VerificacionPaymentResponse createCheckout(CreateVerificacionPayPalRequest request, String userCode) {
        requirePayPalEnabled();
        empresaVerificacionService.validarEmpresaParaPago(request.empresaId(), userCode);

        // Country derived from server (AccessCode) — not from client request to prevent price manipulation
        String countryCode = empresaVerificacionService.resolveCountryForUser(userCode);
        BigDecimal amountUsd = empresaVerificacionService.getPrecioUsd(request.planMonths(), countryCode);

        String externalId  = "VPP-" + UUID.randomUUID();
        String callbackUrl = resolveCallbackUrl(request.callbackUrl());

        VerificacionPaymentOrder order = new VerificacionPaymentOrder();
        order.setExternalId(externalId);
        order.setEmpresaId(request.empresaId());
        order.setUserCode(userCode);
        order.setProvider(PROVIDER);
        order.setStatus(STATUS_PENDING);
        order.setStatusDetail("Orden creada localmente");
        order.setCountryCode(countryCode);
        order.setCurrencyCode("USD");
        order.setPlanMonths(request.planMonths());
        order.setAmountUsd(amountUsd);
        order.setExchangeRateApplied(BigDecimal.ONE);
        order.setAmount(amountUsd);
        order.setPayerName(request.payerName() != null ? request.payerName().trim() : "");
        order.setPayerEmail(request.payerEmail() != null ? request.payerEmail().trim().toLowerCase(Locale.ROOT) : "");
        order.setPayerPhone(request.payerPhone() != null ? request.payerPhone().trim() : null);
        orderRepository.save(order);

        String accessToken = payPalClient.getAccessToken();
        JsonNode ppOrder   = payPalClient.createOrder(buildOrderPayload(order, callbackUrl), accessToken);

        order.setProviderPaymentId(text(ppOrder, "id"));
        String approvalUrl = extractApprovalUrl(ppOrder);
        order.setRedirectUrl(approvalUrl);
        order.setStatusDetail("Orden PayPal creada");
        orderRepository.save(order);

        return new VerificacionPaymentResponse(order.getExternalId(), order.getStatus(),
                null, approvalUrl, order.getCountryCode(), order.getCurrencyCode(),
                order.getPlanMonths(), order.getAmount(), order.getAmountUsd());
    }

    @Transactional
    public VerificacionPaymentStatusResponse capturePayment(String externalId, String paypalOrderId) {
        requirePayPalEnabled();

        VerificacionPaymentOrder order = orderRepository.findByExternalId(externalId)
                .orElseThrow(() -> new IllegalArgumentException("No existe la orden " + externalId));

        if (isFinalStatus(order.getStatus())) {
            return toStatusResponse(order);
        }

        String accessToken = payPalClient.getAccessToken();
        String orderIdToCapture = order.getProviderPaymentId() != null ? order.getProviderPaymentId() : paypalOrderId;

        JsonNode capture = payPalClient.captureOrder(orderIdToCapture, accessToken);
        applyPayPalState(order, capture);
        orderRepository.save(order);

        return toStatusResponse(order);
    }

    @Transactional
    public VerificacionPaymentStatusResponse getOrderStatus(String externalId) {
        VerificacionPaymentOrder order = orderRepository.findByExternalId(externalId)
                .orElseThrow(() -> new IllegalArgumentException("No existe la orden " + externalId));

        if (!isFinalStatus(order.getStatus()) && order.getProviderPaymentId() != null) {
            String accessToken = payPalClient.getAccessToken();
            JsonNode ppOrder   = payPalClient.getOrder(order.getProviderPaymentId(), accessToken);
            String ppStatus    = text(ppOrder, "status");
            if ("COMPLETED".equalsIgnoreCase(ppStatus)) {
                applyPayPalState(order, ppOrder);
                orderRepository.save(order);
            }
        }

        return toStatusResponse(order);
    }

    private void applyPayPalState(VerificacionPaymentOrder order, JsonNode payload) {
        String ppStatus = text(payload, "status");
        order.setStatus(mapPayPalStatus(ppStatus));
        order.setStatusDetail(firstNonBlank(ppStatus, "Actualizado por PayPal"));
        order.setRawProviderPayload(payload.toString());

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
            log.info("[VERIF-PP] Verificacion activada | empresaId={} | evId={}", order.getEmpresaId(), ev.getId());
        } catch (Exception e) {
            log.error("[VERIF-PP] Error activando verificacion | empresaId={}: {}", order.getEmpresaId(), e.getMessage(), e);
        }
    }

    private Map<String, Object> buildOrderPayload(VerificacionPaymentOrder order, String callbackUrl) {
        String fmtAmount = order.getAmount().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();

        Map<String, Object> amount = new LinkedHashMap<>();
        amount.put("currency_code", "USD");
        amount.put("value", fmtAmount);
        amount.put("breakdown", Map.of(
                "item_total", Map.of("currency_code", "USD", "value", fmtAmount)
        ));

        Map<String, Object> item = new LinkedHashMap<>();
        item.put("name", "Verificacion Metro " + order.getPlanMonths() + " meses");
        item.put("quantity", "1");
        item.put("unit_amount", Map.of("currency_code", "USD", "value", fmtAmount));

        Map<String, Object> purchaseUnit = new LinkedHashMap<>();
        purchaseUnit.put("reference_id", order.getExternalId());
        purchaseUnit.put("description", "Verificacion empresa MetroApp - " + order.getPlanMonths() + " meses");
        purchaseUnit.put("amount", amount);
        purchaseUnit.put("items", List.of(item));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("intent", "CAPTURE");
        payload.put("purchase_units", List.of(purchaseUnit));
        payload.put("application_context", Map.of(
                "return_url", buildReturnUrl(callbackUrl, order.getExternalId()),
                "cancel_url", firstNonBlank(payPalProperties.getCancelUrl(), callbackUrl),
                "brand_name", "Metro App",
                "landing_page", "LOGIN",
                "user_action", "PAY_NOW"
        ));
        return payload;
    }

    private String buildReturnUrl(String callbackUrl, String externalId) {
        if (callbackUrl == null || callbackUrl.isBlank()) callbackUrl = "http://localhost:4200";
        String sep = callbackUrl.contains("?") ? "&" : "?";
        return callbackUrl + sep + "verif_pp_ext=" + externalId;
    }

    private String resolveCallbackUrl(String callbackUrl) {
        // Always use the server-configured URL to prevent open redirect attacks.
        // The client-supplied callbackUrl is intentionally ignored.
        if (payPalProperties.getSuccessUrl() != null && !payPalProperties.getSuccessUrl().isBlank()) {
            return payPalProperties.getSuccessUrl();
        }
        return "http://localhost:4200/payment-result";
    }

    private String extractApprovalUrl(JsonNode order) {
        JsonNode links = order.get("links");
        if (links != null && links.isArray()) {
            for (JsonNode link : links) {
                if ("approve".equals(text(link, "rel"))) {
                    return text(link, "href");
                }
            }
        }
        throw new IllegalStateException("PayPal no devolvio URL de aprobacion");
    }

    private String mapPayPalStatus(String status) {
        if (status == null) return STATUS_PENDING;
        return switch (status.toUpperCase(Locale.ROOT)) {
            case "COMPLETED" -> STATUS_PAID;
            case "VOIDED", "EXPIRED" -> STATUS_REJECTED;
            default -> STATUS_PENDING;
        };
    }

    private boolean isFinalStatus(String status) {
        return STATUS_PAID.equals(status) || STATUS_REJECTED.equals(status);
    }

    private void requirePayPalEnabled() {
        if (!payPalProperties.isEnabled()) {
            throw new IllegalStateException("PayPal no esta habilitado");
        }
    }

    private String text(JsonNode node, String field) {
        if (node == null) return null;
        JsonNode child = node.get(field);
        return child == null || child.isNull() ? null : child.asText();
    }

    private String firstNonBlank(String... values) {
        for (String v : values) if (v != null && !v.isBlank()) return v.trim();
        return null;
    }

    private VerificacionPaymentStatusResponse toStatusResponse(VerificacionPaymentOrder o) {
        return new VerificacionPaymentStatusResponse(o.getExternalId(), o.getProvider(),
                o.getStatus(), o.getStatusDetail(), o.getEmpresaVerificacionId(), o.getPaidAt());
    }
}
