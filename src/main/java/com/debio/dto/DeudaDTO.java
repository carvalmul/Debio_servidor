
package com.debio.dto;

import java.math.BigDecimal;
import java.time.Instant;

public class DeudaDTO {

    private Long id;
    private Long personaDeudoraId;
    private Long personaAcreedoraId;
    private String personaDeudora;
    private String personaAcreedora;
    private String concepto;
    private BigDecimal importe;
    private boolean pagada;
    private Instant fechaCreacion;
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

    public Instant getFechaCreacion() {
        return fechaCreacion;
    }

    public void setFechaCreacion(Instant fechaCreacion) {
        this.fechaCreacion = fechaCreacion;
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

    private boolean puedeSolicitarCambio;
    private boolean puedeSolicitarEliminar;
    private boolean puedeResponderCambio;
    private boolean puedeCancelarCambio;
    private String tipoCambio;
    private String conceptoPropuesto;
    private BigDecimal importePropuesto;
    public boolean isPuedeSolicitarCambio() { return puedeSolicitarCambio; }
    public boolean isPuedeSolicitarEliminar() { return puedeSolicitarEliminar; }
    public boolean isPuedeResponderCambio() { return puedeResponderCambio; }
    public boolean isPuedeCancelarCambio() { return puedeCancelarCambio; }
    public String getTipoCambio() { return tipoCambio; }
    public String getConceptoPropuesto() { return conceptoPropuesto; }
    public BigDecimal getImportePropuesto() { return importePropuesto; }
    public void configurarCambio(boolean solicitar, boolean eliminar, boolean responder, boolean cancelar,
            String tipo, String concepto, BigDecimal importe) {
        puedeSolicitarCambio = solicitar;
        puedeSolicitarEliminar = eliminar;
        puedeResponderCambio = responder;
        puedeCancelarCambio = cancelar;
        tipoCambio = tipo;
        conceptoPropuesto = concepto;
        importePropuesto = importe;
    }
    private Long revisionPropuesta;
    public Long getRevisionPropuesta() { return revisionPropuesta; }
    public void setRevisionPropuesta(Long revision) { revisionPropuesta = revision; }
    private boolean compartida;
    private String estado = "ACEPTADA";
    private boolean puedeAceptar;
    private boolean puedeEditar = true;
    private boolean puedeEliminar = true;
    private boolean puedeRegistrarPago = true;
    public boolean isCompartida() { return compartida; }
    public void setCompartida(boolean compartida) { this.compartida = compartida; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public boolean isPuedeAceptar() { return puedeAceptar; }
    public void setPuedeAceptar(boolean puedeAceptar) { this.puedeAceptar = puedeAceptar; }
    public boolean isPuedeEditar() { return puedeEditar; }
    public void setPuedeEditar(boolean puedeEditar) { this.puedeEditar = puedeEditar; }
    public boolean isPuedeEliminar() { return puedeEliminar; }
    public void setPuedeEliminar(boolean puedeEliminar) { this.puedeEliminar = puedeEliminar; }
    public boolean isPuedeRegistrarPago() { return puedeRegistrarPago; }
    public void setPuedeRegistrarPago(boolean puedeRegistrarPago) { this.puedeRegistrarPago = puedeRegistrarPago; }
}
