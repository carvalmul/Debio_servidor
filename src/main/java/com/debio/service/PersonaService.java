package com.debio.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.debio.dto.PersonaDTO;
import com.debio.dto.CrearPersonaDTO;
import com.debio.model.Persona;
import com.debio.model.Usuario;
import com.debio.repository.PersonaRepository;
import com.debio.repository.DeudaRepository;

@Service
public class PersonaService {

    private final PersonaRepository personaRepository;
    private final DeudaRepository deudaRepository;
    private final UsuarioService usuarioService;

    public PersonaService(
            PersonaRepository personaRepository,
            DeudaRepository deudaRepository,
            UsuarioService usuarioService) {

        this.personaRepository = personaRepository;
        this.deudaRepository = deudaRepository;
        this.usuarioService = usuarioService;
    }

    public PersonaDTO crearPersona(CrearPersonaDTO personaDTO) {

        Long usuarioId = usuarioService.obtenerUsuarioActualId();

        Persona persona = new Persona(personaDTO.getNombre());

        persona.setUsuarioId(usuarioId);

        Persona personaGuardada = personaRepository.save(persona);

        return convertirADTO(personaGuardada);
    }

    public List<PersonaDTO> listarPersonas() {

        Long usuarioId = usuarioService.obtenerUsuarioActualId();

        List<Persona> personas =
                personaRepository.findAllByUsuarioId(usuarioId);

        List<PersonaDTO> resultado = new ArrayList<>();

        for (Persona persona : personas) {
            resultado.add(convertirADTO(persona));
        }

        return resultado;
    }

    public PersonaDTO obtenerPersona(Long id) {

        Long usuarioId = usuarioService.obtenerUsuarioActualId();

        Persona persona = personaRepository
                .findByIdAndUsuarioId(id, usuarioId)
                .orElse(null);

        if (persona != null) {
            return convertirADTO(persona);
        }

        return null;
    }

    public PersonaDTO actualizarPersona(
            Long id, CrearPersonaDTO personaDTO) {

        Long usuarioId = usuarioService.obtenerUsuarioActualId();

        Persona persona = personaRepository
                .findByIdAndUsuarioId(id, usuarioId)
                .orElse(null);

        if (persona != null) {

            persona.setNombre(personaDTO.getNombre());

            Persona personaActualizada =
                    personaRepository.save(persona);

            return convertirADTO(personaActualizada);
        }

        return null;
    }

    public PersonaDTO eliminarPersona(Long id) {

        Usuario usuario = usuarioService.obtenerUsuarioActual();

        Persona persona = personaRepository
                .findByIdAndUsuarioId(id, usuario.getId())
                .orElse(null);

        if (persona == null) {
            return null;
        }

        if (id.equals(usuario.getPersonaPropiaId())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No puedes eliminar tu propia persona"
            );
        }

        if (deudaRepository
                .existsByPersonaDeudoraIdOrPersonaAcreedoraId(id, id)) {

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

        return new PersonaDTO(
                persona.getId(),
                persona.getNombre()
        );
    }
}