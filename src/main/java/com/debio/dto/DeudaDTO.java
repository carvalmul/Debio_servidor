
package com.debio.dto;

import java.math.BigDecimal;

public class DeudaDTO {

    private Long id;
    private Long personaDeudoraId;
    private Long personaAcreedoraId;
    private String personaDeudora;
    private String personaAcreedora;
    private String concepto;
    private BigDecimal importe;
    private boolean pagada;
    private BigDecimal totalPagado;
    private BigDecimal importePendiente;

    public DeudaDTO(Long id, Long personaDeudoraId,
                    Long personaAcreedoraId, String personaDeudora,
                    String personaAcreedora, String concepto,
                    BigDecimal importe, boolean pagada,
                    BigDecimal totalPagado, BigDecimal importePendiente) {

        this.id = id;
        this.personaDeudoraId = personaDeudoraId;
        this.personaAcreedoraId = personaAcreedoraId;
        this.personaDeudora = personaDeudora;
        this.personaAcreedora = personaAcreedora;
        this.concepto = concepto;
        this.importe = importe;
        this.pagada = pagada;
        this.totalPagado = totalPagado;
        this.importePendiente = importePendiente;
    }

    public Long getId() {
        return id;
    }

    public Long getPersonaDeudoraId() {
        return personaDeudoraId;
    }

    public Long getPersonaAcreedoraId() {
        return personaAcreedoraId;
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

    public BigDecimal getImporte() {
        return importe;
    }

    public boolean isPagada() {
        return pagada;
    }

    public BigDecimal getTotalPagado() {
        return totalPagado;
    }

    public BigDecimal getImportePendiente() {
        return importePendiente;
    }
}
