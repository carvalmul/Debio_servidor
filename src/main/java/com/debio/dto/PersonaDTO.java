package com.debio.dto;

public class PersonaDTO {

    private Long id;
    private String nombre;
    private boolean tieneDeudas;
    public boolean isTieneDeudas() { return tieneDeudas; }
    public void setTieneDeudas(boolean valor) { tieneDeudas = valor; }
    private Long amistadLocalId;
    public Long getAmistadLocalId() { return amistadLocalId; }
    public void setAmistadLocalId(Long id) { amistadLocalId = id; }

    public PersonaDTO(Long id, String nombre) {
        this.id = id;
        this.nombre = nombre;
    }

    public Long getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }
}
