
package com.debio.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public class PagoDTO {

    private Long id;
    private BigDecimal importe;
    private LocalDate fecha;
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

    public Long getDeudaId() {
        return deudaId;
    }
}
