package com.debio.dto;

import jakarta.validation.constraints.NotBlank;

public class CrearPersonaDTO {

    @NotBlank
    private String nombre;

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }
}
