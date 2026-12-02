package com.debio.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public class DividirGastoDTO {

    @NotBlank
    @Size(max = 255)
    private String concepto;

    @NotNull
    @Positive
    private Long pagadorId;

    @NotNull
    @Positive
    @Digits(integer = 17, fraction = 2)
    private BigDecimal importe;

    @NotNull
    @Size(min = 2, max = 100)
    private List<@NotNull @Positive Long> participantes;

    public String getConcepto() {
        return concepto;
    }

    public void setConcepto(String concepto) {
        this.concepto = concepto;
    }

    public Long getPagadorId() {
        return pagadorId;
    }

    public void setPagadorId(Long pagadorId) {
        this.pagadorId = pagadorId;
    }

    public BigDecimal getImporte() {
        return importe;
    }

    public void setImporte(BigDecimal importe) {
        this.importe = importe;
    }

    public List<@NotNull @Positive Long> getParticipantes() {
        return participantes;
    }

    public void setParticipantes(List<@NotNull @Positive Long> participantes) {
        this.participantes = participantes;
    }
}
