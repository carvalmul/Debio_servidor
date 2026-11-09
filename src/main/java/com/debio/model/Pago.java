package com.debio.model;

import java.time.LocalDate;

import jakarta.validation.constraints.Positive;

public class Pago {

    private Long id;

    @Positive
    private double importe;

    private LocalDate fecha;

    private Long deudaId;

    public Pago(double importe, Long deudaId) {
        this.importe = importe;
        this.deudaId = deudaId;
        this.fecha = LocalDate.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public double getImporte() {
        return importe;
    }

    public void setImporte(double importe) {
        this.importe = importe;
    }

    public LocalDate getFecha() {
        return fecha;
    }

    public void setFecha(LocalDate fecha) {
        this.fecha = fecha;
    }

    public Long getDeudaId() {
        return deudaId;
    }

    public void setDeudaId(Long deudaId) {
        this.deudaId = deudaId;
    }
}
