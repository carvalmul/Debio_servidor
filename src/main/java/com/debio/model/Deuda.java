package com.debio.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public class Deuda {

    private Long id;

    @NotBlank
    private String personaDeudora;

    @NotBlank
    private String personaAcreedora;

    @NotBlank
    private String concepto;

    @Positive
    private double importe;
    private boolean pagada;

    private boolean pagada;

    public Deuda(String personaDeudora,
                 String personaAcreedora,
                 String concepto,
                 double importe) {
        this.personaDeudora = personaDeudora;
        this.personaAcreedora = personaAcreedora;
        this.concepto = concepto;
        this.importe = importe;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getPersonaDeudora() {
        return personaDeudora;
    }

    public void setPersonaDeudora(String personaDeudora) {
        this.personaDeudora = personaDeudora;
    }

    public String getPersonaAcreedora() {
        return personaAcreedora;
    }

    public void setPersonaAcreedora(String personaAcreedora) {
        this.personaAcreedora = personaAcreedora;
    }

    public String getConcepto() {
        return concepto;
    }

    public void setConcepto(String concepto) {
        this.concepto = concepto;
    }

    public double getImporte() {
        return importe;
    }

    public void setImporte(double importe) {
        this.importe = importe;
    }

    public boolean isPagada() {
        return pagada;
    }

    public void setPagada(boolean pagada) {
        this.pagada = pagada;
    }
}
