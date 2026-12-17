package com.example.bdMetro.entity;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.persistence.Entity;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(
    name = "access_code",
    indexes = {
        @Index(name = "idx_ac_pais",        columnList = "pais"),
        @Index(name = "idx_ac_vencimiento", columnList = "fecha_vencimiento"),
        @Index(name = "idx_ac_disabled",    columnList = "disabled"),
        @Index(name = "idx_ac_pais_venc",   columnList = "pais,fecha_vencimiento")
    }
)
public class AccessCode {
    @Id

    private String code;
    @Column(unique = true)
    private String email;
    @Column(columnDefinition = "boolean not null default false")
    private boolean disabled = false;

    @Column(name = "is_legacy", columnDefinition = "boolean not null default false")
    private boolean legacy = false;
    //private String username;
    private String telefono;
    private String provincia;
    private String pais;

    private LocalDate fechaRegistro;
    private LocalDate fechaVencimiento;

    @Column(name = "selected_empresa_id")
    private Long selectedEmpresaId;

    @Column(name = "selected_cliente_id")
    private Long selectedClienteId;

    @Column(name = "max_devices")
    private Integer maxDevices;

    @Column(name = "last_presupuesto_id")
    private Long lastPresupuestoId;

    @Transient
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean sessionKicked;

    @Transient
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String sessionToken;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }
/*
    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }*/

    public String getTelefono() {
        return telefono;
    }

    public void setTelefono(String telefono) {
        this.telefono = telefono;
    }

    public String getProvincia() {
        return provincia;
    }

    public void setProvincia(String provincia) {
        this.provincia = provincia;
    }


    public String getPais() {
        return pais;
    }

    public void setPais(String pais) {
        this.pais = pais;
    }


    public LocalDate getFechaRegistro() {
        return fechaRegistro;
    }

    public void setFechaRegistro(LocalDate fechaRegistro) {
        this.fechaRegistro = fechaRegistro;
    }

    public LocalDate getFechaVencimiento() {
        return fechaVencimiento;
    }

    public void setFechaVencimiento(LocalDate fechaVencimiento) {
        this.fechaVencimiento = fechaVencimiento;
    }

    public boolean isDisabled() {
        return disabled;
    }

    public void setDisabled(boolean disabled) {
        this.disabled = disabled;
    }

    public boolean isLegacy() {
        return legacy;
    }

    public void setLegacy(boolean legacy) {
        this.legacy = legacy;
    }

    public Long getSelectedEmpresaId() {
        return selectedEmpresaId;
    }

    public void setSelectedEmpresaId(Long selectedEmpresaId) {
        this.selectedEmpresaId = selectedEmpresaId;
    }

    public Long getSelectedClienteId() {
        return selectedClienteId;
    }

    public void setSelectedClienteId(Long selectedClienteId) {
        this.selectedClienteId = selectedClienteId;
    }

    public Integer getMaxDevices() {
        return maxDevices;
    }

    public void setMaxDevices(Integer maxDevices) {
        this.maxDevices = maxDevices;
    }

    public Long getLastPresupuestoId() {
        return lastPresupuestoId;
    }

    public void setLastPresupuestoId(Long lastPresupuestoId) {
        this.lastPresupuestoId = lastPresupuestoId;
    }

    public Boolean getSessionKicked() {
        return sessionKicked;
    }

    public void setSessionKicked(Boolean sessionKicked) {
        this.sessionKicked = sessionKicked;
    }

    public String getSessionToken() {
        return sessionToken;
    }

    public void setSessionToken(String sessionToken) {
        this.sessionToken = sessionToken;
    }

    @Transient
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Long empresaCount;

    public Long getEmpresaCount() {
        return empresaCount;
    }

    public void setEmpresaCount(Long empresaCount) {
        this.empresaCount = empresaCount;
    }
}
