package com.debio.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public class CrearDeudaDTO {

    @NotNull
    @Positive
    private Long personaDeudoraId;
    @NotNull
    @Positive
    private Long personaAcreedoraId;
    @NotBlank
    private String concepto;    
    @Positive
    private double importe;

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

    public double getImporte() {
        return importe;
    }

    public void setImporte(double importe) {
        this.importe = importe;
    }
}
