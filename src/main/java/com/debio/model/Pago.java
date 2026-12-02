
package com.debio.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Entity
public class Pago {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @Positive
    @Digits(integer = 17, fraction = 2)
    @Column(precision = 19, scale = 2, nullable = false)
    private BigDecimal importe;

    private LocalDate fecha;

    // Nulo en pagos anteriores a la actualización: no se conoce su hora.
    private Instant fechaHora;

    private Long deudaId;

    public Pago() {
    }

    public Pago(BigDecimal importe, Long deudaId) {
        this(importe, deudaId, Instant.now());
    }

    public Pago(BigDecimal importe, Long deudaId, Instant fechaHora) {
        this.importe = importe;
        this.deudaId = deudaId;
        this.fechaHora = fechaHora.truncatedTo(ChronoUnit.MILLIS);
        this.fecha = this.fechaHora.atOffset(ZoneOffset.UTC).toLocalDate();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public BigDecimal getImporte() {
        return importe;
    }

    public void setImporte(BigDecimal importe) {
        this.importe = importe;
    }

    public LocalDate getFecha() {
        return fecha;
    }

    public void setFecha(LocalDate fecha) {
        this.fecha = fecha;
    }

    public Instant getFechaHora() {
        return fechaHora;
    }

    public Long getDeudaId() {
        return deudaId;
    }

    public void setDeudaId(Long deudaId) {
        this.deudaId = deudaId;
    }

    private String tipo;
    private String compensacionId;
    public String getTipo() { return tipo == null ? "PAGO" : tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public String getCompensacionId() { return compensacionId; }
    public void setCompensacionId(String id) { this.compensacionId = id; }
}
