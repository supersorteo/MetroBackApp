package com.example.bdMetro.payments.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import com.example.bdMetro.payments.config.FxRateProperties;
import com.fasterxml.jackson.databind.JsonNode;

@Service
public class FxRateService {

    private final RestClient fxRestClient;
    private final FxRateProperties properties;

    private final Map<String, CachedRate> cache = new ConcurrentHashMap<>();

    public FxRateService(@Qualifier("fxRestClient") RestClient fxRestClient, FxRateProperties properties) {
        this.fxRestClient = fxRestClient;
        this.properties = properties;
    }

    public BigDecimal getRate(String currencyCode) {
        String normalizedCurrency = normalizeCurrency(currencyCode);
        if (normalizedCurrency.equals(properties.getBaseCurrency())) {
            return BigDecimal.ONE;
        }

        CachedRate cachedRate = cache.get(normalizedCurrency);
        if (cachedRate != null && !cachedRate.isExpired(properties.getCacheMinutes())) {
            return cachedRate.rate();
        }

        try {
            JsonNode response = fxRestClient.get()
                    .uri("/{baseCurrency}", properties.getBaseCurrency())
                    .retrieve()
                    .body(JsonNode.class);

            if (response == null || response.path("result").isMissingNode()) {
                throw new IllegalStateException("No se pudo obtener respuesta del proveedor FX");
            }

            String result = response.path("result").asText("");
            if (!"success".equalsIgnoreCase(result)) {
                throw new IllegalStateException("El proveedor FX devolvio un estado invalido: " + result);
            }

            JsonNode rateNode = response.path("rates").path(normalizedCurrency);
            if (!rateNode.isNumber()) {
                throw new IllegalArgumentException("No existe tasa de cambio para la moneda " + normalizedCurrency);
            }

            BigDecimal rate = rateNode.decimalValue().setScale(6, RoundingMode.HALF_UP);
            cache.put(normalizedCurrency, new CachedRate(rate, Instant.now(), true));
            return rate;
        } catch (Exception exception) {
            BigDecimal fallbackRate = resolveFallbackRate(normalizedCurrency);
            cache.put(normalizedCurrency, new CachedRate(fallbackRate, Instant.now(), false));
            return fallbackRate;
        }
    }

    /** Devuelve true si la tasa en caché vino de la API live (no del fallback). */
    public boolean isLiveRate(String currencyCode) {
        String normalized = normalizeCurrency(currencyCode);
        CachedRate cached = cache.get(normalized);
        return cached != null && !cached.isExpired(properties.getCacheMinutes()) && cached.fromApi();
    }

    /** Invalida el caché para forzar una nueva consulta a la API en el próximo getRate(). */
    public void invalidateCache(String currencyCode) {
        cache.remove(normalizeCurrency(currencyCode));
    }

    /**
     * Obtiene una cotización fresca directamente de la API sin tocar el caché compartido
     * de pagos. Usar solo desde endpoints de administración para mostrar la tasa actual
     * sin afectar las conversiones de pago en curso.
     */
    public Map<String, Object> fetchFreshRate(String currencyCode) {
        String normalized = normalizeCurrency(currencyCode);
        if (normalized.equals(properties.getBaseCurrency())) {
            return Map.of("rate", BigDecimal.ONE, "fromApi", true);
        }
        try {
            JsonNode response = fxRestClient.get()
                    .uri("/{baseCurrency}", properties.getBaseCurrency())
                    .retrieve()
                    .body(JsonNode.class);
            if (response == null || response.path("result").isMissingNode()) {
                throw new IllegalStateException("No se pudo obtener respuesta del proveedor FX");
            }
            if (!"success".equalsIgnoreCase(response.path("result").asText(""))) {
                throw new IllegalStateException("El proveedor FX devolvio un estado invalido");
            }
            JsonNode rateNode = response.path("rates").path(normalized);
            if (!rateNode.isNumber()) {
                throw new IllegalArgumentException("No existe tasa de cambio para la moneda " + normalized);
            }
            BigDecimal rate = rateNode.decimalValue().setScale(6, RoundingMode.HALF_UP);
            return Map.of("rate", rate, "fromApi", true);
        } catch (Exception e) {
            return Map.of("rate", resolveFallbackRate(normalized), "fromApi", false);
        }
    }

    public BigDecimal convertFromUsd(BigDecimal usdAmount, String targetCurrency) {
        if (usdAmount == null) {
            throw new IllegalArgumentException("El monto base en USD es obligatorio");
        }

        BigDecimal rate = getRate(targetCurrency);
        return usdAmount.multiply(rate).setScale(2, RoundingMode.HALF_UP);
    }

    private String normalizeCurrency(String currencyCode) {
        if (currencyCode == null || currencyCode.isBlank()) {
            throw new IllegalArgumentException("La moneda destino es obligatoria");
        }
        return currencyCode.trim().toUpperCase();
    }

    private BigDecimal resolveFallbackRate(String normalizedCurrency) {
        Map<String, BigDecimal> fallbackRates = new LinkedHashMap<>(properties.getFallbackRates());
        if (fallbackRates.isEmpty()) {
            fallbackRates.put("ARS", new BigDecimal("1080.00"));
            fallbackRates.put("UYU", new BigDecimal("42.00"));
            fallbackRates.put("COP", new BigDecimal("3950.00"));
        }

        BigDecimal fallbackRate = fallbackRates.get(normalizedCurrency);
        if (fallbackRate == null) {
            throw new IllegalStateException("No se pudo obtener tasa FX y no existe fallback para " + normalizedCurrency);
        }
        return fallbackRate.setScale(6, RoundingMode.HALF_UP);
    }

    private record CachedRate(BigDecimal rate, Instant fetchedAt, boolean fromApi) {
        private boolean isExpired(long cacheMinutes) {
            return fetchedAt.plus(Duration.ofMinutes(cacheMinutes)).isBefore(Instant.now());
        }
    }
}
