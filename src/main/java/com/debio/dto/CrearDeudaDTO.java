
package com.debio.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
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

    @NotNull
    @Positive
    @Digits(integer = 17, fraction = 2)
    private BigDecimal importe;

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
}
