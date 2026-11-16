package com.debio.repository;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Repository;

import com.debio.model.Persona;

@Repository
public class PersonaRepository {

    private List<Persona> personas = new ArrayList<>();
    private Long siguienteId = 1L;

    public Persona guardar(Persona persona) {
        persona.setId(siguienteId);
        siguienteId++;
        personas.add(persona);
        return persona;
    }

    public Persona buscarPorId(Long id) {
        for (Persona persona : personas) {
            if (persona.getId().equals(id)) {
                return persona;
            }
        }
        return null;
    }

    public List<Persona> buscarTodas() {
        return personas;
    }

    public boolean eliminar(Long id) {
        Persona persona = buscarPorId(id);

        if (persona != null) {
            personas.remove(persona);
            return true;
        }

        return false;
    }

    public Persona actualizar(Persona personaModificada) {
        Persona persona = buscarPorId(personaModificada.getId());

        if (persona != null) {
            persona.setNombre(personaModificada.getNombre());
            return persona;
        }

        return null;
    }
}
