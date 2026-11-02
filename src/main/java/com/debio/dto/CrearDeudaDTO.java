package com.debio.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public class CrearDeudaDTO {

    @NotBlank
    private String personaDeudora;
    @NotBlank
    private String personaAcreedora;
    @NotBlank
    private String concepto;    
    @Positive
    private double importe;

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
}
