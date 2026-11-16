package com.debio.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;

import jakarta.validation.Valid;

import com.debio.dto.CrearPersonaDTO;
import com.debio.dto.PersonaDTO;
import com.debio.service.PersonaService;


@RestController
@RequestMapping("/personas")
public class PersonaController {

    private final PersonaService personaService;

    public PersonaController(PersonaService personaService) {
        this.personaService = personaService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PersonaDTO crearPersona(@Valid @RequestBody CrearPersonaDTO personaDTO) {
        return personaService.crearPersona(personaDTO);
    }

    @GetMapping
    public List<PersonaDTO> listarPersonas() {
        return personaService.listarPersonas();
    }

    @GetMapping("/{id}")
    public PersonaDTO obtenerPersona(@PathVariable Long id) {
        PersonaDTO persona = personaService.obtenerPersona(id);

        if (persona == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Persona no encontrada"
            );
        }

        return persona;
    }

    @PutMapping("/{id}")
    public PersonaDTO actualizarPersona(
            @PathVariable Long id,
            @Valid @RequestBody CrearPersonaDTO personaDTO) {
        PersonaDTO personaActualizada = personaService.actualizarPersona(id, personaDTO);

        if (personaActualizada == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Persona no encontrada"
            );
        }

        return personaActualizada;
    }

    @DeleteMapping("/{id}")
    public PersonaDTO eliminarPersona(@PathVariable Long id) {
        PersonaDTO personaEliminada = personaService.eliminarPersona(id);

        if (personaEliminada == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Persona no encontrada"
            );
        }

        return personaEliminada;
    }
}
