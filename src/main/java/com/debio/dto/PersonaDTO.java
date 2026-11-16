package com.debio.dto;

public class PersonaDTO {

    private Long id;
    private String nombre;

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
