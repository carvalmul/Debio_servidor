package com.debio.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.debio.dto.PersonaDTO;
import com.debio.dto.CrearPersonaDTO;
import com.debio.model.Persona;
import com.debio.model.Usuario;
import com.debio.repository.PersonaRepository;
import com.debio.repository.DeudaRepository;
import com.debio.repository.VinculacionRepository;

@Service
public class PersonaService {

    private final PersonaRepository personaRepository;
    private final DeudaRepository deudaRepository;
    private final UsuarioService usuarioService;
    private final AmistadService amistadService;
    private final VinculacionRepository vinculacionRepository;

    public PersonaService(
            PersonaRepository personaRepository,
            DeudaRepository deudaRepository,
            UsuarioService usuarioService,
            VinculacionRepository vinculacionRepository, AmistadService amistadService) {

        this.personaRepository = personaRepository;
        this.deudaRepository = deudaRepository;
        this.usuarioService = usuarioService;
        this.vinculacionRepository = vinculacionRepository;
        this.amistadService = amistadService;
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

    @Transactional
    public PersonaDTO actualizarPersona(
            Long id, CrearPersonaDTO personaDTO) {

        Long usuarioId = usuarioService.bloquearUsuarioActual().getId();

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

    @Transactional
    public PersonaDTO eliminarPersona(Long id) {

        Usuario usuario = usuarioService.bloquearUsuarioActual();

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

        if (amistadService.buscarPorPersona(id) != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Este contacto está asociado a una amistad; conserva su historial");
        }

        if (deudaRepository
                .existsByPersonaDeudoraIdOrPersonaAcreedoraId(id, id)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No se puede eliminar una persona que tiene deudas asociadas"
            );
        }

        PersonaDTO personaEliminada = convertirADTO(persona);

        vinculacionRepository.deleteByPropietarioIdAndPersonaId(usuario.getId(), id);
        personaRepository.deleteById(id);

        return personaEliminada;
    }

    private PersonaDTO convertirADTO(Persona persona) {

        PersonaDTO dto = new PersonaDTO(persona.getId(), persona.getNombre());
        dto.setAmistadLocalId(persona.getAmistadLocalId());
        dto.setTieneDeudas(deudaRepository.existsByPersonaDeudoraIdOrPersonaAcreedoraId(persona.getId(), persona.getId()));
        return dto;
    }
}
