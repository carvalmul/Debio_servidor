package com.debio.dto;

public class DeudaDTO {

    private Long id;
    private String personaDeudora;
    private String personaAcreedora;
    private String concepto;
    private double importe;
    private boolean pagada;

    public DeudaDTO(Long id,
                    String personaDeudora,
                    String personaAcreedora,
                    String concepto,
                    double importe,
                    boolean pagada) {
        this.id = id;
        this.personaDeudora = personaDeudora;
        this.personaAcreedora = personaAcreedora;
        this.concepto = concepto;
        this.importe = importe;
        this.pagada = pagada;
    }

    public Long getId() {
        return id;
    }

    public String getPersonaDeudora() {
        return personaDeudora;
    }

    public String getPersonaAcreedora() {
        return personaAcreedora;
    }

    public String getConcepto() {
        return concepto;
    }

    public double getImporte() {
        return importe;
    }

    public boolean isPagada() {
        return pagada;
    }
}
