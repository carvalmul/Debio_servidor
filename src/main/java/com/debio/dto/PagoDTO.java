
package com.debio.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;

public class PagoDTO {

    private Long id;
    private BigDecimal importe;
    private LocalDate fecha;
    private Instant fechaHora;
    private Long deudaId;

    public PagoDTO(Long id, BigDecimal importe, LocalDate fecha, Long deudaId) {
        this.id = id;
        this.importe = importe;
        this.fecha = fecha;
        this.deudaId = deudaId;
    }

    public Long getId() {
        return id;
    }

    public BigDecimal getImporte() {
        return importe;
    }

    public LocalDate getFecha() {
        return fecha;
    }

    public Instant getFechaHora() {
        return fechaHora;
    }

    public void setFechaHora(Instant fechaHora) {
        this.fechaHora = fechaHora;
    }

    public Long getDeudaId() {
        return deudaId;
    }

    private String tipo = "PAGO";
    private String compensacionId;
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public String getCompensacionId() { return compensacionId; }
    public void setCompensacionId(String id) { this.compensacionId = id; }
}
