package com.debio.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.debio.dto.VinculacionDTO;
import com.debio.model.Usuario;
import com.debio.model.Vinculacion;
import com.debio.repository.PersonaRepository;
import com.debio.repository.UsuarioRepository;
import com.debio.repository.VinculacionRepository;

@Service
public class VinculacionService {

    private final UsuarioService usuarioService;
    private final UsuarioRepository usuarioRepository;
    private final PersonaRepository personaRepository;
    private final VinculacionRepository vinculacionRepository;

    public VinculacionService(UsuarioService usuarioService,
            UsuarioRepository usuarioRepository, PersonaRepository personaRepository,
            VinculacionRepository vinculacionRepository) {
        this.usuarioService = usuarioService;
        this.usuarioRepository = usuarioRepository;
        this.personaRepository = personaRepository;
        this.vinculacionRepository = vinculacionRepository;
    }

    @Transactional
    public String crearVinculacion(Long personaId) {

        Usuario usuario = usuarioService.obtenerUsuarioActual();
        personaRepository.findByIdAndUsuarioId(personaId, usuario.getId())
                .orElseThrow(() -> noDisponible());

        if (personaId.equals(usuario.getPersonaPropiaId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No puedes vincular tu propia persona");
        }

        Optional<Vinculacion> anterior = vinculacionRepository
                .findByPropietarioIdAndPersonaId(usuario.getId(), personaId);

        if (anterior.isPresent()) {
            Vinculacion vinculacion = anterior.get();
            if (vinculacion.getUsuarioVinculadoId() != null
                    || vinculacion.getCaducidad().isAfter(Instant.now())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Cancela primero la vinculación o invitación existente");
            }
            vinculacionRepository.delete(vinculacion);
            vinculacionRepository.flush();
        }

        String codigo = UUID.randomUUID().toString();
        Vinculacion vinculacion = new Vinculacion(usuario.getId(), personaId,
                protegerCodigo(codigo), Instant.now().plus(24, ChronoUnit.HOURS));

        try {
            vinculacionRepository.saveAndFlush(vinculacion);
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ya existe una invitación para esta persona");
        }
        return codigo;
    }

    @Transactional
    public void aceptarVinculacion(String codigo) {

        Long usuarioId = usuarioService.obtenerUsuarioActualId();
        String normalizado = codigo.trim().toLowerCase(Locale.ROOT);
        Vinculacion vinculacion = vinculacionRepository
                .findByCodigoHash(protegerCodigo(normalizado))
                .orElseThrow(() -> noDisponible());

        if (vinculacion.getUsuarioVinculadoId() != null
                || !vinculacion.getCaducidad().isAfter(Instant.now())) {
            throw noDisponible();
        }

        if (usuarioId.equals(vinculacion.getPropietarioId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No puedes aceptar tu propia invitación");
        }

        personaRepository.findByIdAndUsuarioId(vinculacion.getPersonaId(),
                vinculacion.getPropietarioId()).orElseThrow(() -> noDisponible());

        vinculacion.setUsuarioVinculadoId(usuarioId);
        vinculacion.setCodigoHash(null);
        try {
            vinculacionRepository.saveAndFlush(vinculacion);
        } catch (OptimisticLockingFailureException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "La invitación ya no está disponible");
        }
    }

    @Transactional(readOnly = true)
    public List<VinculacionDTO> listarVinculaciones() {

        Long usuarioId = usuarioService.obtenerUsuarioActualId();
        List<VinculacionDTO> resultado = new ArrayList<>();

        for (Vinculacion vinculacion : vinculacionRepository
                .findAllByPropietarioIdOrUsuarioVinculadoId(usuarioId, usuarioId)) {

            if (personaRepository.findByIdAndUsuarioId(vinculacion.getPersonaId(),
                    vinculacion.getPropietarioId()).isEmpty()) {
                continue;
            }

            boolean enviada = usuarioId.equals(vinculacion.getPropietarioId());
            boolean aceptada = vinculacion.getUsuarioVinculadoId() != null;
            if (!aceptada && !vinculacion.getCaducidad().isAfter(Instant.now())) {
                continue;
            }

            String nombreSolicitante = null;
            String nombreVinculado = null;
            Long personaId = null;

            if (enviada) {
                personaId = vinculacion.getPersonaId();
                if (aceptada) {
                    nombreVinculado = obtenerNombre(vinculacion.getUsuarioVinculadoId());
                }
            } else {
                nombreSolicitante = obtenerNombre(vinculacion.getPropietarioId());
            }

            resultado.add(new VinculacionDTO(vinculacion.getId(), personaId,
                    enviada ? "ENVIADA" : "RECIBIDA", aceptada ? "ACEPTADA" : "PENDIENTE",
                    nombreSolicitante, nombreVinculado));
        }
        return resultado;
    }

    @Transactional
    public void eliminarVinculacion(Long id) {

        Long usuarioId = usuarioService.obtenerUsuarioActualId();
        Vinculacion vinculacion = vinculacionRepository.findById(id)
                .orElseThrow(() -> noDisponible());

        if (!usuarioId.equals(vinculacion.getPropietarioId())
                && !usuarioId.equals(vinculacion.getUsuarioVinculadoId())) {
            throw noDisponible();
        }

        vinculacionRepository.delete(vinculacion);
        try {
            vinculacionRepository.flush();
        } catch (OptimisticLockingFailureException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "La vinculación ha cambiado. Actualiza e inténtalo de nuevo");
        }
    }

    private String obtenerNombre(Long usuarioId) {
        return usuarioRepository.findById(usuarioId).map(Usuario::getNombre)
                .orElse("Cuenta de Debio");
    }

    private ResponseStatusException noDisponible() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Invitación o vinculación no disponible");
    }

    private String protegerCodigo(String codigo) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(codigo.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
