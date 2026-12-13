package com.example.bdMetro.payments.controller;

import com.example.bdMetro.payments.dto.CreateVerificacionMpRequest;
import com.example.bdMetro.payments.dto.CreateVerificacionPayPalRequest;
import com.example.bdMetro.payments.dto.VerificacionPaymentResponse;
import com.example.bdMetro.payments.dto.VerificacionPaymentStatusResponse;
import com.example.bdMetro.payments.service.VerificacionMpPaymentService;
import com.example.bdMetro.payments.service.VerificacionPayPalService;
import com.example.bdMetro.payments.service.WebhookAsyncDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/payments/verificacion")
public class VerificacionPaymentController {

    private final VerificacionMpPaymentService mpService;
    private final VerificacionPayPalService payPalService;
    private final WebhookAsyncDispatcher dispatcher;

    public VerificacionPaymentController(
            VerificacionMpPaymentService mpService,
            VerificacionPayPalService payPalService,
            WebhookAsyncDispatcher dispatcher
    ) {
        this.mpService = mpService;
        this.payPalService = payPalService;
        this.dispatcher = dispatcher;
    }

    @PostMapping("/checkout")
    public ResponseEntity<?> createMpCheckout(
            @RequestBody CreateVerificacionMpRequest request,
            HttpServletRequest httpRequest
    ) {
        String userCode = httpRequest.getHeader("X-User-Code");
        if (userCode == null || userCode.isBlank()) {
            return ResponseEntity.status(401).body(Map.of("error", "Autenticación requerida"));
        }
        try {
            VerificacionPaymentResponse response = mpService.createCheckout(request, userCode);
            return ResponseEntity.ok(response);
        } catch (SecurityException e) {
            return ResponseEntity.status(403).body(Map.of("error", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(503).body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/status/{externalId}")
    public ResponseEntity<?> getStatus(
            @PathVariable String externalId,
            @RequestParam(required = false) String paymentId
    ) {
        try {
            VerificacionPaymentStatusResponse response;
            if (externalId.startsWith("VPP-")) {
                response = payPalService.getOrderStatus(externalId);
            } else {
                response = mpService.getOrderStatus(externalId, paymentId);
            }
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping("/paypal/create")
    public ResponseEntity<?> createPayPalOrder(
            @RequestBody CreateVerificacionPayPalRequest request,
            HttpServletRequest httpRequest
    ) {
        String userCode = httpRequest.getHeader("X-User-Code");
        if (userCode == null || userCode.isBlank()) {
            return ResponseEntity.status(401).body(Map.of("error", "Autenticación requerida"));
        }
        try {
            VerificacionPaymentResponse response = payPalService.createCheckout(request, userCode);
            return ResponseEntity.ok(response);
        } catch (SecurityException e) {
            return ResponseEntity.status(403).body(Map.of("error", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(503).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/paypal/capture")
    public ResponseEntity<?> capturePayPal(
            @RequestParam String externalId,
            @RequestParam(required = false) String token
    ) {
        try {
            VerificacionPaymentStatusResponse response = payPalService.capturePayment(externalId, token);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(503).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/mercadopago/webhook")
    public ResponseEntity<Void> mercadoPagoWebhook(
            @RequestParam(value = "data.id", required = false) String dataId,
            @RequestParam(required = false) String type,
            @org.springframework.web.bind.annotation.RequestHeader(value = "x-signature", required = false) String xSignature,
            @org.springframework.web.bind.annotation.RequestHeader(value = "x-request-id", required = false) String xRequestId,
            @RequestBody(required = false) String rawBody
    ) {
        dispatcher.dispatchVerificacionMercadoPago(xSignature, xRequestId, dataId, type, rawBody);
        return ResponseEntity.ok().build();
    }
}
