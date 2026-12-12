package com.example.bdMetro.dto;

import java.math.BigDecimal;

public class EmpresaVerificacionAdminDto {
    private Long id;
    private Long empresaId;
    private String empresaNombre;
    private String cuilCuit;
    private Integer planMonths;
    private BigDecimal amountUsd;
    private BigDecimal precioLocal;
    private String moneda;
    private String createdAt;
    private String expiresAt;
    private String status;
    private String cancelReason;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getEmpresaId() { return empresaId; }
    public void setEmpresaId(Long empresaId) { this.empresaId = empresaId; }

    public String getEmpresaNombre() { return empresaNombre; }
    public void setEmpresaNombre(String empresaNombre) { this.empresaNombre = empresaNombre; }

    public String getCuilCuit() { return cuilCuit; }
    public void setCuilCuit(String cuilCuit) { this.cuilCuit = cuilCuit; }

    public Integer getPlanMonths() { return planMonths; }
    public void setPlanMonths(Integer planMonths) { this.planMonths = planMonths; }

    public BigDecimal getAmountUsd() { return amountUsd; }
    public void setAmountUsd(BigDecimal amountUsd) { this.amountUsd = amountUsd; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public String getExpiresAt() { return expiresAt; }
    public void setExpiresAt(String expiresAt) { this.expiresAt = expiresAt; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public BigDecimal getPrecioLocal() { return precioLocal; }
    public void setPrecioLocal(BigDecimal precioLocal) { this.precioLocal = precioLocal; }

    public String getMoneda() { return moneda; }
    public void setMoneda(String moneda) { this.moneda = moneda; }

    public String getCancelReason() { return cancelReason; }
    public void setCancelReason(String cancelReason) { this.cancelReason = cancelReason; }

    private String empresaPhone;
    public String getEmpresaPhone() { return empresaPhone; }
    public void setEmpresaPhone(String empresaPhone) { this.empresaPhone = empresaPhone; }
}
