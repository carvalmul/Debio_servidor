package com.debio.dto;

public class VinculacionDTO {

    private Long id;
    private Long personaId;
    private String direccion;
    private String estado;
    private String nombreSolicitante;
    private String nombreVinculado;

    public VinculacionDTO(Long id, Long personaId, String direccion, String estado, String nombreSolicitante, String nombreVinculado) {
        this.id = id;
        this.personaId = personaId;
        this.direccion = direccion;
        this.estado = estado;
        this.nombreSolicitante = nombreSolicitante;
        this.nombreVinculado = nombreVinculado;
    }

    public Long getId() {
        return id;
    }

    public Long getPersonaId() {
        return personaId;
    }

    public String getDireccion() {
        return direccion;
    }

    public String getEstado() {
        return estado;
    }

    public String getNombreSolicitante() {
        return nombreSolicitante;
    }

    public String getNombreVinculado() {
        return nombreVinculado;
    }
}
