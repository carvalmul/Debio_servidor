package com.debio.model;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

@Entity
public class Deuda {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long personaDeudoraId;
    private Long personaAcreedoraId;
    @NotBlank
    private String concepto;
    @Positive
    private double importe;
    private boolean pagada;

    public Deuda() {
    }

    public Deuda(Long personaDeudoraId,
                 Long personaAcreedoraId,
                 String concepto,
                 double importe) {
        this.personaDeudoraId = personaDeudoraId;
        this.personaAcreedoraId = personaAcreedoraId;
        this.concepto = concepto;
        this.importe = importe;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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
