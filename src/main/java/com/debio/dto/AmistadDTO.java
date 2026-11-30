package com.debio.dto;

public class AmistadDTO {
    private final Long id;
    private final String nombre;
    private final String estado;
    private final String direccion;
    private final Long personaId;

    public AmistadDTO(Long id, String nombre, String estado, String direccion, Long personaId) {
        this.id = id;
        this.nombre = nombre;
        this.estado = estado;
        this.direccion = direccion;
        this.personaId = personaId;
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public String getEstado() { return estado; }
    public String getDireccion() { return direccion; }
    public Long getPersonaId() { return personaId; }
}
