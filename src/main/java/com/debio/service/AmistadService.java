package com.debio.service;

import java.time.Instant;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import com.debio.repository.DeudaRepository;
import com.debio.repository.VinculacionRepository;
import com.debio.model.Deuda;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.debio.dto.AmistadDTO;
import com.debio.model.Amistad;
import com.debio.model.Persona;
import com.debio.model.Usuario;
import com.debio.repository.AmistadRepository;
import com.debio.repository.PersonaRepository;
import com.debio.repository.UsuarioRepository;

@Service
public class AmistadService {
    private final AmistadRepository amistadRepository;
    private final PersonaRepository personaRepository;
    private final UsuarioRepository usuarioRepository;
    private final UsuarioService usuarioService;
    private final CorreoService correoService;
    private final EntityManager entityManager;
    private final DeudaRepository deudaRepository;
    private final VinculacionRepository vinculacionRepository;
    private static final Logger LOGGER = LoggerFactory.getLogger(AmistadService.class);

    public AmistadService(AmistadRepository amistadRepository, PersonaRepository personaRepository,
            UsuarioRepository usuarioRepository, UsuarioService usuarioService, CorreoService correoService,
            EntityManager entityManager, DeudaRepository deudaRepository, VinculacionRepository vinculacionRepository) {
        this.amistadRepository = amistadRepository;
        this.personaRepository = personaRepository;
        this.usuarioRepository = usuarioRepository;
        this.usuarioService = usuarioService;
        this.correoService = correoService;
        this.entityManager = entityManager;
        this.deudaRepository = deudaRepository;
        this.vinculacionRepository = vinculacionRepository;
    }

    @Transactional
    public void solicitar(String email) {
        Usuario actual = usuarioService.obtenerUsuarioActual();
        entityManager.refresh(actual, LockModeType.PESSIMISTIC_WRITE);
        actual = usuarioService.obtenerUsuarioActual();

        Usuario otro = usuarioRepository
                .findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .orElse(null);

        if (otro == null || !otro.isEmailVerificado()
                || actual.getId().equals(otro.getId())) {
            return;
        }

        Long a = Math.min(actual.getId(), otro.getId());
        Long b = Math.max(actual.getId(), otro.getId());

        Amistad amistad = amistadRepository
                .findByUsuarioAIdAndUsuarioBId(a, b)
                .orElse(null);

        if (amistad != null) {
            amistad = bloquear(amistad.getId(), actual.getId());

            if ("ACEPTADA".equals(amistad.getEstado())
                    || "PENDIENTE".equals(amistad.getEstado())) {
                return;
            }

            // Permitir recuperar una amistad anterior sin esperar 24 horas.
            boolean amistadAnterior = "REVOCADA".equals(amistad.getEstado())
                    && amistad.getPersonaAId() != null
                    && amistad.getPersonaBId() != null;

            // Mantener la protección antispam para solicitudes
            // rechazadas o canceladas.
            if (!amistadAnterior && Instant.now().isBefore(
                    amistad.getSolicitada().plusSeconds(86400))) {
                return;
            }
        }

        if (amistadRepository.countBySolicitanteIdAndSolicitadaAfter(
                actual.getId(), Instant.now().minusSeconds(86400)) >= 10) {
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Has alcanzado el límite diario de solicitudes");
        }

        if (amistad == null) {
            amistad = new Amistad(a, b, actual.getId());
        } else {
            amistad.solicitar(actual.getId());
        }

        amistadRepository.saveAndFlush(amistad);
        correoService.enviarAmistad(otro.getEmail(), actual.getNombre());
    }

    public List<AmistadDTO> listar() {
        Long usuarioId = usuarioService.obtenerUsuarioActualId();
        List<AmistadDTO> resultado = new ArrayList<>();
        for (Amistad amistad : amistadRepository.findAllByUsuarioAIdOrUsuarioBId(usuarioId, usuarioId)) {
            Usuario otro = buscarUsuario(amistad.otroUsuario(usuarioId));
            resultado.add(new AmistadDTO(amistad.getId(), otro.getNombre(), amistad.getEstado(),
                    amistad.getSolicitanteId().equals(usuarioId) ? "ENVIADA" : "RECIBIDA",
                    amistad.personaDelOtro(usuarioId)));
        }
        return resultado;
    }

    @Transactional
    public void aceptar(Long id) {
        Long actual = usuarioService.obtenerUsuarioActualId();
        Amistad amistad = bloquear(id, actual);
        if (!"PENDIENTE".equals(amistad.getEstado()) || amistad.getSolicitanteId().equals(actual)) {
            throw conflicto("Solo el destinatario puede aceptar la solicitud pendiente");
        }
        Usuario a = buscarUsuario(amistad.getUsuarioAId());
        Usuario b = buscarUsuario(amistad.getUsuarioBId());
        if (!a.isEmailVerificado() || !b.isEmailVerificado()) {
            throw conflicto("Ambas cuentas deben tener el correo verificado");
        }
        if (amistad.getPersonaAId() == null) {
            amistad.setPersonaAId(crearContacto(a, b));
        }
        if (amistad.getPersonaBId() == null) {
            amistad.setPersonaBId(crearContacto(b, a));
        }
        amistad.setEstado("ACEPTADA");
        amistadRepository.save(amistad);
    }

    // La amistad ya está aceptada. El propietario elige explícitamente su contacto local.
    @Transactional
    public int vincularContacto(Long id, Long personaId) {
        Usuario actual = usuarioService.bloquearUsuarioActual();
        Amistad amistad = bloquear(id, actual.getId());
        if (!"ACEPTADA".equals(amistad.getEstado())) throw conflicto("La amistad debe estar aceptada");
        Long amigoId = amistad.personaDelOtro(actual.getId());
        if (personaId.equals(actual.getPersonaPropiaId()) || personaId.equals(amigoId)) {
            throw conflicto("Selecciona un contacto local distinto de tu amigo y de ti");
        }
        Persona local = personaRepository.findByIdAndUsuarioId(personaId, actual.getId()).orElseThrow(this::noEncontrada);
        if (buscarPorPersona(personaId) != null || vinculacionRepository.findByPropietarioIdAndPersonaId(actual.getId(), personaId).isPresent()) {
            throw conflicto("Este contacto ya tiene otra vinculación");
        }
        if (local.getAmistadLocalId() != null && !id.equals(local.getAmistadLocalId())) {
            throw conflicto("El contacto local ya está relacionado con otro amigo");
        }
        local.setAmistadLocalId(id);
        personaRepository.save(local);
        int propuestas = 0;
        for (Deuda deuda : deudaRepository.findAllByUsuarioId(actual.getId())) {
            if (esCompartible(deuda, actual, personaId)) {
                prepararPropuesta(deuda, actual, amistad);
                deudaRepository.save(deuda);
                propuestas++;
            }
        }
        deudaRepository.flush();
        if (propuestas > 0) avisarPropuestas(actual, amistad);
        return propuestas;
    }

    private boolean esCompartible(Deuda deuda, Usuario actual, Long contacto) {
        Long propia = actual.getPersonaPropiaId();
        return deuda.getAmistadId() == null
                && ((propia.equals(deuda.getPersonaDeudoraId()) && contacto.equals(deuda.getPersonaAcreedoraId()))
                || (contacto.equals(deuda.getPersonaDeudoraId()) && propia.equals(deuda.getPersonaAcreedoraId())));
    }

    // Reparación explícita de una fusión anterior: no es posible deducir automáticamente
    // si un contacto fue fusionado. El usuario confirma cuál era su contacto local.
    @Transactional
    public void separarContactoAnterior(Long id) {
        Usuario actual = usuarioService.bloquearUsuarioActual();
        Amistad amistad = bloquear(id, actual.getId());
        if (!"ACEPTADA".equals(amistad.getEstado())) throw conflicto("La amistad debe estar aceptada");
        Long anteriorId = amistad.personaDelOtro(actual.getId());
        Persona local = personaRepository.findByIdAndUsuarioId(anteriorId, actual.getId()).orElseThrow(this::noEncontrada);
        for (Persona persona : personaRepository.findAllByUsuarioId(actual.getId())) {
            if (id.equals(persona.getAmistadLocalId())) throw conflicto("Ya existe un contacto local relacionado");
        }
        Long nuevoId = crearContacto(actual, buscarUsuario(amistad.otroUsuario(actual.getId())));
        if (amistad.getUsuarioAId().equals(actual.getId())) amistad.setPersonaAId(nuevoId);
        else amistad.setPersonaBId(nuevoId);
        local.setAmistadLocalId(id);
        personaRepository.save(local);
        amistadRepository.saveAndFlush(amistad);
        for (Deuda deuda : deudaRepository.findAllByUsuarioId(actual.getId())) {
            if (!id.equals(deuda.getAmistadId())) continue;
            if (deuda.isImportadaDeLocal() && "PENDIENTE".equals(deuda.getEstadoCompartida())) continue;
            if (anteriorId.equals(deuda.getPersonaDeudoraId())) deuda.setPersonaDeudoraId(nuevoId);
            if (anteriorId.equals(deuda.getPersonaAcreedoraId())) deuda.setPersonaAcreedoraId(nuevoId);
            deudaRepository.save(deuda);
        }
        deudaRepository.flush();
    }

    private void prepararPropuesta(Deuda deuda, Usuario actual, Amistad amistad) {
        Long otro = amistad.otroUsuario(actual.getId());
        boolean soyDeudor = actual.getPersonaPropiaId().equals(deuda.getPersonaDeudoraId());
        deuda.setAmistadId(amistad.getId());
        deuda.setUsuarioDeudorId(soyDeudor ? actual.getId() : otro);
        deuda.setUsuarioAcreedorId(soyDeudor ? otro : actual.getId());
        deuda.setEstadoCompartida("PENDIENTE");
        deuda.setImportadaDeLocal(true);
    }

    @Transactional
    public void compartirExistente(Long deudaId) {
        Usuario actual = usuarioService.bloquearUsuarioActual();
        Deuda deuda = deudaRepository.findByIdAndUsuarioId(deudaId, actual.getId()).orElseThrow(this::noEncontrada);
        Long contactoId = actual.getPersonaPropiaId().equals(deuda.getPersonaDeudoraId())
                ? deuda.getPersonaAcreedoraId() : deuda.getPersonaDeudoraId();
        Persona contacto = personaRepository.findByIdAndUsuarioId(contactoId, actual.getId()).orElseThrow(this::noEncontrada);
        Amistad amistad = buscarPorPersona(contactoId);
        if (amistad == null && contacto.getAmistadLocalId() != null) {
            amistad = buscar(contacto.getAmistadLocalId(), actual.getId());
        }
        if (amistad == null) throw conflicto("Primero vincula el contacto con un amigo");
        amistad = bloquear(amistad.getId(), actual.getId());
        if (!"ACEPTADA".equals(amistad.getEstado()) || !esCompartible(deuda, actual, contactoId)) {
            throw conflicto("Solo se pueden compartir deudas privadas entre tú y tu amigo");
        }
        prepararPropuesta(deuda, actual, amistad);
        deudaRepository.saveAndFlush(deuda);
        avisarPropuestas(actual, amistad);
    }

    private void avisarPropuestas(Usuario actual, Amistad amistad) {
        String email = buscarUsuario(amistad.otroUsuario(actual.getId())).getEmail();
        String nombre = actual.getNombre();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try { correoService.enviarDeuda(email, nombre); }
                catch (RuntimeException e) { LOGGER.warn("No se pudo enviar el aviso de deudas vinculadas"); }
            }
        });
    }

    @Transactional
    public void cancelar(Long id) {
        Long actual = usuarioService.obtenerUsuarioActualId();
        Amistad amistad = bloquear(id, actual);

        boolean aceptada = "ACEPTADA".equals(amistad.getEstado());

        if (!aceptada && !"PENDIENTE".equals(amistad.getEstado())) {
            return;
        }

        // Conservar los contactos y las deudas históricas.
        for (Deuda deuda : deudaRepository.findAllByAmistadId(id)) {
            if ("PENDIENTE".equals(deuda.getEstadoCompartida())) {
                if (deuda.isImportadaDeLocal()) {
                    deuda.volverAPrivada();
                } else {
                    deuda.setEstadoCompartida("RECHAZADA");
                }

                deudaRepository.save(deuda);
            }
        }

        // Diferenciar una amistad eliminada de una solicitud cancelada.
        if (aceptada) {
            amistad.setEstado("REVOCADA");
        } else {
            amistad.setEstado("CANCELADA");
        }

        amistadRepository.save(amistad);
    }

    public Amistad bloquear(Long id, Long usuarioId) {
        Amistad amistad = amistadRepository.findOneById(id).orElseThrow(this::noEncontrada);
        entityManager.refresh(amistad, LockModeType.PESSIMISTIC_WRITE);
        if (!amistad.incluye(usuarioId)) throw noEncontrada();
        return amistad;
    }

    public Amistad buscar(Long id, Long usuarioId) {
        Amistad amistad = amistadRepository.findById(id).orElseThrow(this::noEncontrada);
        if (!amistad.incluye(usuarioId)) throw noEncontrada();
        return amistad;
    }

    public Amistad buscarPorPersona(Long personaId) {
        return amistadRepository.findByPersonaAIdOrPersonaBId(personaId, personaId).orElse(null);
    }

    public Usuario buscarUsuario(Long id) {
        return usuarioRepository.findById(id).orElseThrow(this::noEncontrada);
    }

    private Long crearContacto(Usuario propietario, Usuario otro) {
        Persona persona = new Persona(otro.getNombre());
        persona.setUsuarioId(propietario.getId());
        return personaRepository.save(persona).getId();
    }

    private ResponseStatusException noEncontrada() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Solicitud no encontrada");
    }

    private ResponseStatusException conflicto(String mensaje) {
        return new ResponseStatusException(HttpStatus.CONFLICT, mensaje);
    }
}
