package com.debio.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Entity
public class Deuda {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long usuarioId;
    private Long personaDeudoraId;
    private Long personaAcreedoraId;

    @NotBlank
    private String concepto;

    @NotNull
    @Positive
    @Digits(integer = 17, fraction = 2)
    @Column(precision = 19, scale = 2, nullable = false)
    private BigDecimal importe;

    private boolean pagada;

    // Nulo en las deudas antiguas, cuya fecha de creación no se guardaba.
    private Instant fechaCreacion;

    public Deuda() {
    }

    public Deuda(Long personaDeudoraId,
                 Long personaAcreedoraId,
                 String concepto,
                 BigDecimal importe) {

        this.personaDeudoraId = personaDeudoraId;
        this.personaAcreedoraId = personaAcreedoraId;
        this.concepto = concepto;
        this.importe = importe;
        this.fechaCreacion = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }

    public Instant getFechaCreacion() {
        return fechaCreacion;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUsuarioId() {
        return usuarioId;
    }

    public void setUsuarioId(Long usuarioId) {
        this.usuarioId = usuarioId;
    }

    public Long getPersonaDeudoraId() {
        return personaDeudoraId;
    }

    public void setPersonaDeudoraId(Long personaDeudoraId) {
        this.personaDeudoraId = personaDeudoraId;
    }

    public Long getPersonaAcreedoraId() {
        return personaAcreedoraId;
    }

    public void setPersonaAcreedoraId(Long personaAcreedoraId) {
        this.personaAcreedoraId = personaAcreedoraId;
    }

    public String getConcepto() {
        return concepto;
    }

    public void setConcepto(String concepto) {
        this.concepto = concepto;
    }

    public BigDecimal getImporte() {
        return importe;
    }

    public void setImporte(BigDecimal importe) {
        this.importe = importe;
    }

    public boolean isPagada() {
        return pagada;
    }

    public void setPagada(boolean pagada) {
        this.pagada = pagada;
    }

    // Nulos en deudas locales y antiguas: no se comparten sin consentimiento.
    private Long amistadId;
    private Long usuarioDeudorId;
    private Long usuarioAcreedorId;
    private String estadoCompartida;
    // Nullable for existing PostgreSQL rows. Only set for proposals from private debts.
    private Boolean importadaDeLocal;
    private Long revisionPropuesta;
    private Long solicitanteCambioId;
    private String tipoCambio;
    private String conceptoPropuesto;
    @Column(precision = 19, scale = 2)
    private BigDecimal importePropuesto;
    public Long getSolicitanteCambioId() { return solicitanteCambioId; }
    public String getTipoCambio() { return tipoCambio; }
    public String getConceptoPropuesto() { return conceptoPropuesto; }
    public BigDecimal getImportePropuesto() { return importePropuesto; }
    public void solicitarCambio(Long usuario, String tipo, String concepto, BigDecimal importe) {
        solicitanteCambioId = usuario;
        tipoCambio = tipo;
        conceptoPropuesto = concepto;
        importePropuesto = importe;
        avanzarRevisionPropuesta();
    }
    public void limpiarCambio() {
        solicitanteCambioId = null;
        tipoCambio = null;
        conceptoPropuesto = null;
        importePropuesto = null;
        avanzarRevisionPropuesta();
    }
    public Long getRevisionPropuesta() { return revisionPropuesta; }
    public void avanzarRevisionPropuesta() { revisionPropuesta = revisionPropuesta == null ? 1L : revisionPropuesta + 1; }
    public boolean isImportadaDeLocal() { return Boolean.TRUE.equals(importadaDeLocal); }
    public void setImportadaDeLocal(Boolean valor) { importadaDeLocal = valor; }
    public void volverAPrivada() {
        amistadId = null;
        usuarioDeudorId = null;
        usuarioAcreedorId = null;
        estadoCompartida = null;
        importadaDeLocal = null;
        avanzarRevisionPropuesta();
    }
    public Long getAmistadId() { return amistadId; }
    public void setAmistadId(Long amistadId) { this.amistadId = amistadId; }
    public Long getUsuarioDeudorId() { return usuarioDeudorId; }
    public void setUsuarioDeudorId(Long id) { this.usuarioDeudorId = id; }
    public Long getUsuarioAcreedorId() { return usuarioAcreedorId; }
    public void setUsuarioAcreedorId(Long id) { this.usuarioAcreedorId = id; }
    public String getEstadoCompartida() { return estadoCompartida; }
    public void setEstadoCompartida(String estado) { this.estadoCompartida = estado; }
}
