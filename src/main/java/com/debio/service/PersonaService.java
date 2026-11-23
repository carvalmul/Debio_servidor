
package com.debio.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.debio.dto.PersonaDTO;
import com.debio.model.Persona;
import com.debio.repository.PersonaRepository;
import com.debio.dto.CrearPersonaDTO;
import com.debio.repository.DeudaRepository;

@Service
public class PersonaService {

    private final PersonaRepository personaRepository;
    private final DeudaRepository deudaRepository;

    public PersonaService(PersonaRepository personaRepository, DeudaRepository deudaRepository) {
        this.personaRepository = personaRepository;
        this.deudaRepository = deudaRepository;
    }

    public PersonaDTO crearPersona(CrearPersonaDTO personaDTO) {
        Persona persona = new Persona(personaDTO.getNombre());

        Persona personaGuardada = personaRepository.save(persona);

        return convertirADTO(personaGuardada);
    }

    public List<PersonaDTO> listarPersonas() {
        List<Persona> personas = personaRepository.findAll();
        List<PersonaDTO> resultado = new ArrayList<>();

        for (Persona persona : personas) {
            resultado.add(convertirADTO(persona));
        }

        return resultado;
    }

    public PersonaDTO obtenerPersona(Long id) {
        Persona persona = personaRepository.findById(id).orElse(null);

        if (persona != null) {
            return convertirADTO(persona);
        }

        return null;
    }

    public PersonaDTO actualizarPersona(Long id, CrearPersonaDTO personaDTO) {
        Persona persona = personaRepository.findById(id).orElse(null);

        if (persona != null) {
            persona.setNombre(personaDTO.getNombre());

            Persona personaActualizada = personaRepository.save(persona);

            return convertirADTO(personaActualizada);
        }

        return null;
    }

    public PersonaDTO eliminarPersona(Long id) {
        Persona persona = personaRepository.findById(id).orElse(null);

        if (persona == null) {
            return null;
        }

        if (deudaRepository.existsByPersonaDeudoraIdOrPersonaAcreedoraId(id, id)) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "No se puede eliminar una persona que tiene deudas asociadas"
            );
        }

        PersonaDTO personaEliminada = convertirADTO(persona);
        personaRepository.deleteById(id);

        return personaEliminada;
    }

    private PersonaDTO convertirADTO(Persona persona) {
        return new PersonaDTO(persona.getId(), persona.getNombre());
    }
}
