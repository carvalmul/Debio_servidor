package com.debio.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.server.ResponseStatusException;

import com.debio.dto.CrearDeudaDTO;
import com.debio.dto.DeudaDTO;
import com.debio.dto.DividirGastoDTO;
import com.debio.model.Amistad;
import com.debio.model.Deuda;
import com.debio.model.Pago;
import com.debio.model.Persona;
import com.debio.model.Usuario;
import com.debio.repository.DeudaRepository;
import com.debio.repository.PagoRepository;
import com.debio.repository.PersonaRepository;

@Service
public class DeudaService {
    private final DeudaRepository deudaRepository;
    private final PagoRepository pagoRepository;
    private final PersonaRepository personaRepository;
    private final UsuarioService usuarioService;
    private final AmistadService amistadService;
    private final EntityManager entityManager;
    private final CorreoService correoService;
    private static final Logger LOGGER = LoggerFactory.getLogger(DeudaService.class);

    public DeudaService(DeudaRepository deudaRepository, PagoRepository pagoRepository,
            PersonaRepository personaRepository, UsuarioService usuarioService,
            AmistadService amistadService, EntityManager entityManager, CorreoService correoService) {
        this.deudaRepository = deudaRepository;
        this.pagoRepository = pagoRepository;
        this.personaRepository = personaRepository;
        this.usuarioService = usuarioService;
        this.amistadService = amistadService;
        this.entityManager = entityManager;
        this.correoService = correoService;
    }

    public List<DeudaDTO> listarDeudas() {
        Usuario usuario = usuarioService.obtenerUsuarioActual();
        Map<Long, Deuda> deudas = new LinkedHashMap<>();
        for (Deuda deuda : deudaRepository.findAllByUsuarioId(usuario.getId())) {
            deudas.put(deuda.getId(), deuda);
        }
        for (Deuda deuda : deudaRepository.findAllByUsuarioDeudorIdOrUsuarioAcreedorId(usuario.getId(), usuario.getId())) {
            if (deuda.getAmistadId() != null) deudas.put(deuda.getId(), deuda);
        }
        List<DeudaDTO> resultado = new ArrayList<>();
        for (Deuda deuda : deudas.values()) {
            resultado.add(convertirADTO(deuda, usuario));
        }
        return resultado;
    }

    public DeudaDTO obtenerDeuda(Long id) {
        Usuario usuario = usuarioService.obtenerUsuarioActual();
        Deuda deuda = buscarVisible(id, usuario.getId());
        return deuda == null ? null : convertirADTO(deuda, usuario);
    }

    @Transactional
    public DeudaDTO crearDeuda(CrearDeudaDTO datos) {
        Usuario usuario = usuarioService.bloquearUsuarioActual();
        Persona deudor = validarPersonaExiste(datos.getPersonaDeudoraId(), usuario.getId());
        Persona acreedor = validarPersonaExiste(datos.getPersonaAcreedoraId(), usuario.getId());
        validarPersonasDistintas(deudor, acreedor);
        validarParticipacionPropia(usuario, deudor, acreedor);
        Deuda deuda = new Deuda(deudor.getId(), acreedor.getId(), datos.getConcepto(), datos.getImporte());
        deuda.setUsuarioId(usuario.getId());

        Amistad amistadDeudor = amistadService.buscarPorPersona(deudor.getId());
        Amistad amistadAcreedor = amistadService.buscarPorPersona(acreedor.getId());
        if (amistadDeudor != null || amistadAcreedor != null) {
            boolean soyDeudor = deudor.getId().equals(usuario.getPersonaPropiaId());
            boolean soyAcreedor = acreedor.getId().equals(usuario.getPersonaPropiaId());
            Amistad amistad = soyDeudor ? amistadAcreedor : soyAcreedor ? amistadDeudor : null;
            if (amistad == null) {
                throw error(HttpStatus.BAD_REQUEST, "Una deuda compartida debe incluirte a ti y a un amigo");
            }
            amistad = amistadService.bloquear(amistad.getId(), usuario.getId());
            if (!"ACEPTADA".equals(amistad.getEstado())) {
                throw error(HttpStatus.CONFLICT, "La amistad no está activa");
            }
            Long otro = amistad.otroUsuario(usuario.getId());
            deuda.setAmistadId(amistad.getId());
            deuda.setUsuarioDeudorId(soyDeudor ? usuario.getId() : otro);
            deuda.setUsuarioAcreedorId(soyAcreedor ? usuario.getId() : otro);
            deuda.setEstadoCompartida("PENDIENTE");
            avisarPropuesta(amistadService.buscarUsuario(otro).getEmail(), usuario.getNombre());
        }
        deudaRepository.saveAndFlush(deuda);
        if (deuda.getAmistadId() == null) compensarPrivadas(usuario);
        return convertirADTO(deuda, usuario);
    }

    @Transactional
    public DeudaDTO actualizarDeuda(Long id, CrearDeudaDTO datos) {
        Usuario usuario = usuarioService.bloquearUsuarioActual();
        Deuda deuda = buscarVisible(id, usuario.getId());
        if (deuda == null) return null;
        if (deuda.getAmistadId() != null) {
            Amistad amistad = amistadService.bloquear(deuda.getAmistadId(), usuario.getId());
            entityManager.refresh(deuda);
            if (!usuario.getId().equals(deuda.getUsuarioId()) || !"PENDIENTE".equals(deuda.getEstadoCompartida())) {
                throw error(HttpStatus.CONFLICT, "Solo puedes editar tus propuestas pendientes; las deudas aceptadas requieren acuerdo de ambos");
            }
            DeudaDTO visible = convertirADTO(deuda, usuario);
            if (!visible.getPersonaDeudoraId().equals(datos.getPersonaDeudoraId())
                    || !visible.getPersonaAcreedoraId().equals(datos.getPersonaAcreedoraId())) {
                throw error(HttpStatus.CONFLICT, "No puedes cambiar los participantes de una propuesta; cancélala y crea otra");
            }
            BigDecimal pagado = totalPagadoInterno(id);
            if (datos.getImporte().compareTo(pagado) < 0) {
                throw error(HttpStatus.BAD_REQUEST, "El nuevo importe no puede ser inferior al total ya pagado");
            }
            deuda.setConcepto(datos.getConcepto());
            deuda.setImporte(datos.getImporte());
            deuda.avanzarRevisionPropuesta();
            deuda.setPagada(pagado.compareTo(deuda.getImporte()) == 0);
            return convertirADTO(deudaRepository.saveAndFlush(deuda), usuario);
        }
        Persona deudor = validarPersonaExiste(datos.getPersonaDeudoraId(), usuario.getId());
        Persona acreedor = validarPersonaExiste(datos.getPersonaAcreedoraId(), usuario.getId());
        validarPersonasDistintas(deudor, acreedor);
        validarParticipacionPropia(usuario, deudor, acreedor);
        if ((!deudor.getId().equals(deuda.getPersonaDeudoraId()) && amistadService.buscarPorPersona(deudor.getId()) != null)
                || (!acreedor.getId().equals(deuda.getPersonaAcreedoraId()) && amistadService.buscarPorPersona(acreedor.getId()) != null)) {
            throw error(HttpStatus.CONFLICT, "Crea una nueva deuda compartida con consentimiento de tu amigo");
        }
        if (tieneCompensaciones(id) && (!deudor.getId().equals(deuda.getPersonaDeudoraId())
                || !acreedor.getId().equals(deuda.getPersonaAcreedoraId()))) {
            throw error(HttpStatus.CONFLICT, "No puedes cambiar los participantes de una deuda compensada");
        }
        BigDecimal totalPagado = totalPagadoInterno(id);
        if (datos.getImporte().compareTo(totalPagado) < 0) {
            throw error(HttpStatus.BAD_REQUEST, "El nuevo importe no puede ser inferior al total ya pagado");
        }
        deuda.setPersonaDeudoraId(deudor.getId());
        deuda.setPersonaAcreedoraId(acreedor.getId());
        deuda.setConcepto(datos.getConcepto());
        deuda.setImporte(datos.getImporte());
        deuda.setPagada(totalPagado.compareTo(deuda.getImporte()) >= 0);
        deudaRepository.saveAndFlush(deuda);
        if (deuda.getAmistadId() == null) compensarPrivadas(usuario);
        return convertirADTO(deuda, usuario);
    }

    @Transactional
    public DeudaDTO eliminarDeuda(Long id) {
        Usuario usuario = usuarioService.bloquearUsuarioActual();
        Deuda deuda = buscarVisible(id, usuario.getId());
        if (deuda == null) return null;
        if (deuda.getAmistadId() != null) {
            amistadService.bloquear(deuda.getAmistadId(), usuario.getId());
            entityManager.refresh(deuda);
            if (!usuario.getId().equals(deuda.getUsuarioId()) || "ACEPTADA".equals(deuda.getEstadoCompartida())) {
                throw error(HttpStatus.CONFLICT, "No puedes eliminar una deuda compartida aceptada o creada por tu amigo");
            }
        }
        if (deuda.isImportadaDeLocal() && "PENDIENTE".equals(deuda.getEstadoCompartida())) {
            deuda.volverAPrivada();
            return convertirADTO(deudaRepository.saveAndFlush(deuda), usuario);
        }
        if (tieneCompensaciones(id)) {
            throw error(HttpStatus.CONFLICT, "No puedes eliminar una deuda con compensaciones");
        }
        DeudaDTO respuesta = convertirADTO(deuda, usuario);
        pagoRepository.deleteByDeudaId(id);
        deudaRepository.deleteById(id);
        return respuesta;
    }

    // Los cambios de una deuda aceptada requieren la confirmación de la otra cuenta.
    // Los pagos y las compensaciones existentes nunca se eliminan por esta vía.
    @Transactional
    public DeudaDTO solicitarCambio(Long id, CrearDeudaDTO datos, boolean eliminar) {
        Usuario usuario = usuarioService.bloquearUsuarioActual();
        Deuda deuda = obtenerDeudaVisible(id);
        if (deuda.getAmistadId() == null) throw error(HttpStatus.CONFLICT, "La deuda es privada");
        Amistad amistad = amistadService.bloquear(deuda.getAmistadId(), usuario.getId());
        entityManager.refresh(deuda);
        if (!"ACEPTADA".equals(deuda.getEstadoCompartida()) || deuda.getTipoCambio() != null) {
            throw error(HttpStatus.CONFLICT, "La deuda no está aceptada o ya tiene una solicitud pendiente");
        }
        if (eliminar) {
            if (!pagoRepository.findByDeudaId(id).isEmpty()) {
                throw error(HttpStatus.CONFLICT, "No se puede borrar una deuda compartida con historial de pagos o compensaciones");
            }
            deuda.solicitarCambio(usuario.getId(), "ELIMINAR", null, null);
        } else {
            DeudaDTO visible = convertirADTO(deuda, usuario);
            if (!visible.getPersonaDeudoraId().equals(datos.getPersonaDeudoraId())
                    || !visible.getPersonaAcreedoraId().equals(datos.getPersonaAcreedoraId())) {
                throw error(HttpStatus.CONFLICT, "Los participantes no se pueden cambiar");
            }
            if (datos.getImporte().compareTo(totalPagadoInterno(id)) < 0) {
                throw error(HttpStatus.BAD_REQUEST, "El importe no puede ser inferior al total pagado");
            }
            deuda.solicitarCambio(usuario.getId(), "EDITAR", datos.getConcepto(), datos.getImporte());
        }
        deudaRepository.saveAndFlush(deuda);
        avisarCambio(amistad, usuario, false);
        return convertirADTO(deuda, usuario);
    }

    @Transactional
    public DeudaDTO solicitarPago(Long id, BigDecimal importe) {
        Usuario usuario = usuarioService.bloquearUsuarioActual();
        Deuda deuda = obtenerDeudaVisible(id);
        if (deuda.getAmistadId() == null) {
            throw error(HttpStatus.CONFLICT, "Los pagos privados se registran directamente");
        }
        Amistad amistad = amistadService.bloquear(deuda.getAmistadId(), usuario.getId());
        entityManager.refresh(deuda);
        if (!usuario.getId().equals(deuda.getUsuarioDeudorId())) {
            throw error(HttpStatus.FORBIDDEN, "Solo el deudor puede solicitar confirmar un pago");
        }
        if (!"ACEPTADA".equals(deuda.getEstadoCompartida()) || deuda.getTipoCambio() != null) {
            throw error(HttpStatus.CONFLICT, "La deuda debe estar aceptada y sin solicitudes pendientes");
        }
        if (importe == null || importe.signum() <= 0 || importe.scale() > 2
                || (long) importe.precision() - importe.scale() > 17) {
            throw error(HttpStatus.BAD_REQUEST, "Introduce un importe positivo válido, con hasta dos decimales");
        }
        BigDecimal pendiente = deuda.getImporte().subtract(totalPagadoInterno(id));
        if (importe.compareTo(pendiente) > 0) {
            throw error(HttpStatus.BAD_REQUEST, "El pago supera el importe pendiente");
        }
        deuda.solicitarCambio(usuario.getId(), "PAGO", null, importe);
        deudaRepository.saveAndFlush(deuda);
        avisarCambio(amistad, usuario, true);
        return convertirADTO(deuda, usuario);
    }

    private void avisarCambio(Amistad amistad, Usuario usuario, boolean pago) {
        String email = amistadService.buscarUsuario(amistad.otroUsuario(usuario.getId())).getEmail();
        String nombre = usuario.getNombre();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    if (pago) correoService.enviarSolicitudPago(email, nombre);
                    else correoService.enviarCambioDeuda(email, nombre);
                } catch (RuntimeException e) {
                    LOGGER.warn("No se pudo enviar el aviso de cambio de deuda");
                }
            }
        });
    }

    @Transactional
    public void responderCambio(Long id, Long revision, String accion) {
        Usuario usuario = usuarioService.bloquearUsuarioActual();
        Deuda deuda = obtenerDeudaVisible(id);
        if (deuda.getAmistadId() == null) throw error(HttpStatus.CONFLICT, "La deuda es privada");
        Amistad amistad = amistadService.bloquear(deuda.getAmistadId(), usuario.getId());
        entityManager.refresh(deuda);
        if (!"ACEPTADA".equals(deuda.getEstadoCompartida()) || deuda.getTipoCambio() == null
                || !java.util.Objects.equals(revision, deuda.getRevisionPropuesta())) {
            throw error(HttpStatus.CONFLICT, "La solicitud ha cambiado. Actualiza los datos");
        }
        boolean solicitante = usuario.getId().equals(deuda.getSolicitanteCambioId());
        if ("CANCELAR".equals(accion)) {
            if (!solicitante) throw error(HttpStatus.FORBIDDEN, "Solo el solicitante puede cancelar");
        } else if ("ACEPTAR".equals(accion) || "RECHAZAR".equals(accion)) {
            if (solicitante) throw error(HttpStatus.FORBIDDEN, "Solo la otra persona puede responder");
        } else throw error(HttpStatus.BAD_REQUEST, "Acción inválida");
        if ("ACEPTAR".equals(accion)) {
            if ("ELIMINAR".equals(deuda.getTipoCambio())) {
                if (!pagoRepository.findByDeudaId(id).isEmpty()) {
                    throw error(HttpStatus.CONFLICT, "La deuda tiene pagos nuevos. Rechaza o cancela la solicitud");
                }
                deudaRepository.delete(deuda);
                deudaRepository.flush();
                return;
            }
            BigDecimal pagado = totalPagadoInterno(id);
            if ("PAGO".equals(deuda.getTipoCambio())) {
                if (!usuario.getId().equals(deuda.getUsuarioAcreedorId())) {
                    throw error(HttpStatus.FORBIDDEN, "Solo el acreedor puede confirmar el pago");
                }
                BigDecimal importe = deuda.getImportePropuesto();
                BigDecimal pendiente = deuda.getImporte().subtract(pagado);
                if (importe.signum() <= 0 || importe.compareTo(pendiente) > 0) {
                    throw error(HttpStatus.CONFLICT, "El saldo ha cambiado. Rechaza o cancela la solicitud");
                }
                pagoRepository.saveAndFlush(new Pago(importe, id));
                deuda.setPagada(importe.compareTo(pendiente) == 0);
            } else if ("EDITAR".equals(deuda.getTipoCambio())) {
                if (deuda.getImportePropuesto().compareTo(pagado) < 0) {
                    throw error(HttpStatus.CONFLICT, "Hay pagos nuevos. Rechaza o cancela la solicitud");
                }
                deuda.setConcepto(deuda.getConceptoPropuesto());
                deuda.setImporte(deuda.getImportePropuesto());
                deuda.setPagada(pagado.compareTo(deuda.getImporte()) == 0);
            } else {
                throw error(HttpStatus.CONFLICT, "Tipo de solicitud desconocido");
            }
        }
        deuda.limpiarCambio();
        deudaRepository.saveAndFlush(deuda);
        if ("ACEPTAR".equals(accion)) compensar(amistad);
    }

    @Transactional
    public DeudaDTO responderDeuda(Long id, boolean aceptar, Long revision) {
        Usuario usuario = usuarioService.obtenerUsuarioActual();
        Deuda deuda = obtenerDeudaVisible(id);
        if (deuda.getAmistadId() == null) throw error(HttpStatus.BAD_REQUEST, "La deuda es privada");
        Amistad amistad = amistadService.bloquear(deuda.getAmistadId(), usuario.getId());
        entityManager.refresh(deuda);
        if (!"PENDIENTE".equals(deuda.getEstadoCompartida()) || usuario.getId().equals(deuda.getUsuarioId())) {
            throw error(HttpStatus.CONFLICT, "Solo tu amigo puede responder a tu propuesta pendiente");
        }
        if (aceptar && !java.util.Objects.equals(deuda.getRevisionPropuesta(), revision)) {
            throw error(HttpStatus.CONFLICT, "La propuesta ha cambiado. Actualiza y revisa sus datos antes de aceptar");
        }
        if (aceptar && !"ACEPTADA".equals(amistad.getEstado())) {
            throw error(HttpStatus.CONFLICT, "La amistad ya no está activa");
        }
        deuda.setEstadoCompartida(aceptar ? "ACEPTADA" : "RECHAZADA");
        if (!aceptar && deuda.isImportadaDeLocal()) {
            DeudaDTO respuesta = convertirADTO(deuda, usuario);
            deuda.volverAPrivada();
            deudaRepository.saveAndFlush(deuda);
            return respuesta;
        }
        if (aceptar && deuda.isImportadaDeLocal()) {
            Long propietario = deuda.getUsuarioId();
            Long propia = amistadService.buscarUsuario(propietario).getPersonaPropiaId();
            Long amigo = amistad.personaDelOtro(propietario);
            boolean propietarioDeudor = propietario.equals(deuda.getUsuarioDeudorId());
            deuda.setPersonaDeudoraId(propietarioDeudor ? propia : amigo);
            deuda.setPersonaAcreedoraId(propietarioDeudor ? amigo : propia);
        }
        deudaRepository.saveAndFlush(deuda);
        if (aceptar) compensar(amistad);
        return convertirADTO(deuda, usuario);
    }

    // Se llama con el bloqueo de la amistad adquirido. Ambas partes de la compensación
    // se guardan en la misma transacción, sin borrar importes originales.
    private void compensar(Amistad amistad) {
        List<Deuda> aDebe = new ArrayList<>();
        List<Deuda> bDebe = new ArrayList<>();
        deudaRepository.flush();
        for (Deuda deuda : deudaRepository.findAllByAmistadId(amistad.getId())) {
            // El bloqueo de amistad ya está adquirido; leer el estado confirmado.
            entityManager.refresh(deuda);
            if (!"ACEPTADA".equals(deuda.getEstadoCompartida()) || deuda.isPagada()) continue;
            if (amistad.getUsuarioAId().equals(deuda.getUsuarioDeudorId())) aDebe.add(deuda);
            else bDebe.add(deuda);
        }
        compensarListas(aDebe, bDebe);
    }

    // Las deudas privadas solo se compensan dentro de la misma cuenta y contacto.
    // Todas las operaciones privadas de escritura tienen el bloqueo del usuario.
    private void compensarPrivadas(Usuario usuario) {
        Long propia = usuario.getPersonaPropiaId();
        Map<Long, List<Deuda>> debo = new LinkedHashMap<>();
        Map<Long, List<Deuda>> meDeben = new LinkedHashMap<>();
        for (Deuda deuda : deudaRepository.findAllByUsuarioId(usuario.getId())) {
            if (deuda.getAmistadId() != null || deuda.isPagada()) continue;
            if (propia.equals(deuda.getPersonaDeudoraId())) {
                debo.computeIfAbsent(deuda.getPersonaAcreedoraId(), k -> new ArrayList<>()).add(deuda);
            } else if (propia.equals(deuda.getPersonaAcreedoraId())) {
                meDeben.computeIfAbsent(deuda.getPersonaDeudoraId(), k -> new ArrayList<>()).add(deuda);
            }
        }
        for (Long contacto : debo.keySet()) {
            if (meDeben.containsKey(contacto)) compensarListas(debo.get(contacto), meDeben.get(contacto));
        }
    }

    @Transactional
    public void compensarPendientes() {
        Usuario usuario = usuarioService.bloquearUsuarioActual();
        compensarPrivadas(usuario);
        // Reconciliar también las deudas compartidas que ya estaban aceptadas.
        java.util.Set<Long> ids = new java.util.TreeSet<>();
        for (Deuda deuda : deudaRepository.findAllByUsuarioDeudorIdOrUsuarioAcreedorId(usuario.getId(), usuario.getId())) {
            if (deuda.getAmistadId() != null) ids.add(deuda.getAmistadId());
        }
        for (Long id : ids) compensar(amistadService.bloquear(id, usuario.getId()));
    }

    @Transactional
    public void compensarPrivadasActuales() {
        compensarPrivadas(usuarioService.bloquearUsuarioActual());
    }

    private boolean tieneCompensaciones(Long id) {
        return pagoRepository.findByDeudaId(id).stream().anyMatch(p -> "COMPENSACION".equals(p.getTipo()));
    }

    private void compensarListas(List<Deuda> aDebe, List<Deuda> bDebe) {
        aDebe.sort(Comparator.comparing(Deuda::getId));
        bDebe.sort(Comparator.comparing(Deuda::getId));
        for (Deuda a : aDebe) {
            for (Deuda b : bDebe) {
                BigDecimal pendienteA = a.getImporte().subtract(totalPagadoInterno(a.getId()));
                BigDecimal pendienteB = b.getImporte().subtract(totalPagadoInterno(b.getId()));
                BigDecimal cantidad = pendienteA.min(pendienteB);
                if (cantidad.signum() <= 0) continue;
                String referencia = UUID.randomUUID().toString();
                Instant fechaHora = Instant.now();
                registrarCompensacion(a, cantidad, referencia, pendienteA, fechaHora);
                registrarCompensacion(b, cantidad, referencia, pendienteB, fechaHora);
            }
        }
    }

    private void registrarCompensacion(Deuda deuda, BigDecimal importe, String referencia, BigDecimal pendiente, Instant fechaHora) {
        Pago pago = new Pago(importe, deuda.getId(), fechaHora);
        pago.setTipo("COMPENSACION");
        pago.setCompensacionId(referencia);
        pagoRepository.save(pago);
        deuda.setPagada(importe.compareTo(pendiente) == 0);
        deudaRepository.save(deuda);
    }

    public BigDecimal calcularTotalQueDebo(Long personaId) {
        return calcularSaldo(personaId, true);
    }

    public BigDecimal calcularTotalQueMeDeben(Long personaId) {
        return calcularSaldo(personaId, false);
    }

    private BigDecimal calcularSaldo(Long personaId, boolean debo) {
        validarPersonaExiste(personaId, usuarioService.obtenerUsuarioActualId());
        BigDecimal total = BigDecimal.ZERO;
        for (DeudaDTO deuda : listarDeudas()) {
            Long persona = debo ? deuda.getPersonaDeudoraId() : deuda.getPersonaAcreedoraId();
            if (personaId.equals(persona) && "ACEPTADA".equals(deuda.getEstado())) {
                total = total.add(deuda.getImportePendiente());
            }
        }
        return total;
    }

    public BigDecimal calcularSaldoNeto(Long personaId) {
        return calcularTotalQueMeDeben(personaId).subtract(calcularTotalQueDebo(personaId));
    }

    public BigDecimal calcularTotalPagado(Long id) {
        obtenerDeudaVisible(id);
        return totalPagadoInterno(id);
    }

    private BigDecimal totalPagadoInterno(Long id) {
        BigDecimal total = BigDecimal.ZERO;
        for (Pago pago : pagoRepository.findByDeudaId(id)) total = total.add(pago.getImporte());
        return total;
    }

    private Deuda buscarVisible(Long id, Long usuarioId) {
        Deuda deuda = deudaRepository.findById(id).orElse(null);
        if (deuda == null) return null;
        if (deuda.getAmistadId() == null) return usuarioId.equals(deuda.getUsuarioId()) ? deuda : null;
        if (!usuarioId.equals(deuda.getUsuarioDeudorId()) && !usuarioId.equals(deuda.getUsuarioAcreedorId())) return null;
        return deuda;
    }

    public Deuda obtenerDeudaVisible(Long id) {
        Deuda deuda = buscarVisible(id, usuarioService.obtenerUsuarioActualId());
        if (deuda == null) throw error(HttpStatus.NOT_FOUND, "Deuda no encontrada");
        return deuda;
    }

    // Solo el acreedor puede registrar dinero realmente recibido. Las propuestas no cuentan.
    // El bloqueo compartido evita que un pago compita con una compensación.
    public Deuda obtenerDeudaParaPago(Long id, boolean modificar) {
        Usuario usuario = usuarioService.bloquearUsuarioActual();
        Deuda deuda = obtenerDeudaVisible(id);
        if (deuda.getAmistadId() != null) {
            amistadService.bloquear(deuda.getAmistadId(), usuario.getId());
            entityManager.refresh(deuda);
            if (!"ACEPTADA".equals(deuda.getEstadoCompartida())) {
                throw error(HttpStatus.CONFLICT, "La deuda debe estar aceptada");
            }
            if (!usuario.getId().equals(deuda.getUsuarioAcreedorId())) {
                throw error(HttpStatus.FORBIDDEN, "Solo el acreedor puede registrar un pago recibido");
            }
            if (modificar) throw error(HttpStatus.CONFLICT, "Los pagos compartidos conservan su historial");
            if ("PAGO".equals(deuda.getTipoCambio())) {
                throw error(HttpStatus.CONFLICT, "Responde primero a la solicitud de pago pendiente");
            }
        }
        return deuda;
    }

    private Persona validarPersonaExiste(Long personaId, Long usuarioId) {
        return personaRepository.findByIdAndUsuarioId(personaId, usuarioId)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Persona no encontrada"));
    }

    private void validarPersonasDistintas(Persona deudor, Persona acreedor) {
        if (deudor.getId().equals(acreedor.getId())) {
            throw error(HttpStatus.BAD_REQUEST, "Una persona no puede deberse dinero a sí misma");
        }
    }

    private void validarParticipacionPropia(Usuario usuario, Persona deudor, Persona acreedor) {
        Long propia = usuario.getPersonaPropiaId();
        if (!propia.equals(deudor.getId()) && !propia.equals(acreedor.getId())) {
            throw error(HttpStatus.BAD_REQUEST, "Debes participar en la deuda como deudor o acreedor");
        }
    }

    private DeudaDTO convertirADTO(Deuda deuda, Usuario usuario) {
        Long deudorId = deuda.getPersonaDeudoraId();
        Long acreedorId = deuda.getPersonaAcreedoraId();
        boolean compartida = deuda.getAmistadId() != null;
        if (compartida) {
            Amistad amistad = amistadService.buscar(deuda.getAmistadId(), usuario.getId());
            Long otroId = amistad.personaDelOtro(usuario.getId());
            boolean debo = usuario.getId().equals(deuda.getUsuarioDeudorId());
            deudorId = debo ? usuario.getPersonaPropiaId() : otroId;
            acreedorId = debo ? otroId : usuario.getPersonaPropiaId();
        }
        Persona deudor = validarPersonaExiste(deudorId, usuario.getId());
        Persona acreedor = validarPersonaExiste(acreedorId, usuario.getId());
        BigDecimal total = totalPagadoInterno(deuda.getId());
        BigDecimal pendiente = deuda.getImporte().subtract(total).max(BigDecimal.ZERO);
        DeudaDTO dto = new DeudaDTO(deuda.getId(), deudorId, acreedorId, deudor.getNombre(), acreedor.getNombre(),
                deuda.getConcepto(), deuda.getImporte(), deuda.isPagada(), total, pendiente);
        dto.setFechaCreacion(deuda.getFechaCreacion());
        dto.setCompartida(compartida);
        if (!compartida && tieneCompensaciones(deuda.getId())) dto.setPuedeEliminar(false);
        if (compartida) {
            dto.setEstado(deuda.getEstadoCompartida());
            dto.setRevisionPropuesta(deuda.getRevisionPropuesta());
            boolean creador = usuario.getId().equals(deuda.getUsuarioId());
            boolean aceptada = "ACEPTADA".equals(dto.getEstado());
            dto.setPuedeAceptar(!creador && "PENDIENTE".equals(dto.getEstado()));
            dto.setPuedeEditar(creador && "PENDIENTE".equals(dto.getEstado()));
            dto.setPuedeEliminar(creador && !aceptada);
            // El deudor solicita confirmar el pago; el acreedor puede registrarlo directamente.
            boolean acreedorActual = usuario.getId().equals(deuda.getUsuarioAcreedorId());
            dto.setPuedeRegistrarPago(aceptada && pendiente.signum() > 0
                    && !"PAGO".equals(deuda.getTipoCambio())
                    && (acreedorActual || deuda.getTipoCambio() == null));
            boolean cambio = deuda.getTipoCambio() != null;
            boolean solicitante = usuario.getId().equals(deuda.getSolicitanteCambioId());
            dto.configurarCambio(aceptada && !cambio, aceptada && !cambio && total.signum() == 0,
                    aceptada && cambio && !solicitante, aceptada && cambio && solicitante,
                    deuda.getTipoCambio(), deuda.getConceptoPropuesto(), deuda.getImportePropuesto());
        }
        return dto;
    }

    private ResponseStatusException error(HttpStatus estado, String mensaje) {
        return new ResponseStatusException(estado, mensaje);
    }

    @Transactional
    public List<DeudaDTO> dividirGasto(DividirGastoDTO datos) {

        Usuario usuario = usuarioService.bloquearUsuarioActual();
        Long usuarioId = usuario.getId();
        List<Long> participantes = new ArrayList<>(datos.getParticipantes());

        if (new HashSet<>(participantes).size() != participantes.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No repitas participantes");
        }

        validarPersonaExiste(datos.getPagadorId(), usuarioId);
        for (Long id : participantes) {
            validarPersonaExiste(id, usuarioId);
        }

        if (!usuario.getPersonaPropiaId().equals(datos.getPagadorId())) {
            throw error(HttpStatus.BAD_REQUEST, "Solo puedes repartir gastos que has adelantado tú");
        }

        // El orden debe coincidir con la vista previa del frontend.
        Collections.sort(participantes);
        BigDecimal cantidad = BigDecimal.valueOf(participantes.size());
        BigDecimal parte = datos.getImporte().divide(cantidad, 2, RoundingMode.DOWN);
        BigDecimal centimo = new BigDecimal("0.01");

        if (parte.compareTo(centimo) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Debe corresponder al menos un céntimo por participante");
        }

        int centimosRestantes = datos.getImporte().subtract(parte.multiply(cantidad))
                .movePointRight(2).intValueExact();

        List<DeudaDTO> resultado = new ArrayList<>();
        for (int i = 0; i < participantes.size(); i++) {
            Long personaId = participantes.get(i);
            BigDecimal importe = parte;
            if (i < centimosRestantes) {
                importe = importe.add(centimo);
            }
            if (personaId.equals(datos.getPagadorId())) {
                continue;
            }

            CrearDeudaDTO deuda = new CrearDeudaDTO();
            deuda.setPersonaDeudoraId(personaId);
            deuda.setPersonaAcreedoraId(datos.getPagadorId());
            deuda.setConcepto(datos.getConcepto().trim());
            deuda.setImporte(importe);
            resultado.add(crearDeuda(deuda));
        }
        return resultado;
    }



    private void avisarPropuesta(String email, String nombre) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    correoService.enviarDeuda(email, nombre);
                } catch (RuntimeException e) {
                    LOGGER.warn("No se pudo enviar el aviso de una propuesta de deuda");
                }
            }
        });
    }
}
