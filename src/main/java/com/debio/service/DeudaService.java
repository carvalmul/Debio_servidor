package com.debio.service;

import java.math.BigDecimal;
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
        return convertirADTO(deudaRepository.save(deuda), usuario);
    }

    @Transactional
    public DeudaDTO actualizarDeuda(Long id, CrearDeudaDTO datos) {
        Usuario usuario = usuarioService.bloquearUsuarioActual();
        Deuda deuda = buscarVisible(id, usuario.getId());
        if (deuda == null) return null;
        if (deuda.getAmistadId() != null) {
            throw error(HttpStatus.CONFLICT, "No se puede editar una deuda compartida; cancela la propuesta pendiente y crea otra");
        }
        Persona deudor = validarPersonaExiste(datos.getPersonaDeudoraId(), usuario.getId());
        Persona acreedor = validarPersonaExiste(datos.getPersonaAcreedoraId(), usuario.getId());
        validarPersonasDistintas(deudor, acreedor);
        if ((!deudor.getId().equals(deuda.getPersonaDeudoraId()) && amistadService.buscarPorPersona(deudor.getId()) != null)
                || (!acreedor.getId().equals(deuda.getPersonaAcreedoraId()) && amistadService.buscarPorPersona(acreedor.getId()) != null)) {
            throw error(HttpStatus.CONFLICT, "Crea una nueva deuda compartida con consentimiento de tu amigo");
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
        return convertirADTO(deudaRepository.save(deuda), usuario);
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
            return convertirADTO(deudaRepository.save(deuda), usuario);
        }
        DeudaDTO respuesta = convertirADTO(deuda, usuario);
        pagoRepository.deleteByDeudaId(id);
        deudaRepository.deleteById(id);
        return respuesta;
    }

    @Transactional
    public DeudaDTO responderDeuda(Long id, boolean aceptar) {
        Usuario usuario = usuarioService.obtenerUsuarioActual();
        Deuda deuda = obtenerDeudaVisible(id);
        if (deuda.getAmistadId() == null) throw error(HttpStatus.BAD_REQUEST, "La deuda es privada");
        Amistad amistad = amistadService.bloquear(deuda.getAmistadId(), usuario.getId());
        entityManager.refresh(deuda);
        if (!"PENDIENTE".equals(deuda.getEstadoCompartida()) || usuario.getId().equals(deuda.getUsuarioId())) {
            throw error(HttpStatus.CONFLICT, "Solo tu amigo puede responder a tu propuesta pendiente");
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
        deudaRepository.saveAndFlush(deuda);
        if (aceptar) compensar(amistad);
        return convertirADTO(deuda, usuario);
    }

    // Se llama con el bloqueo de la amistad adquirido. Ambas partes de la compensación
    // se guardan en la misma transacción, sin borrar importes originales.
    private void compensar(Amistad amistad) {
        List<Deuda> aDebe = new ArrayList<>();
        List<Deuda> bDebe = new ArrayList<>();
        for (Deuda deuda : deudaRepository.findAllByAmistadId(amistad.getId())) {
            if (!"ACEPTADA".equals(deuda.getEstadoCompartida()) || deuda.isPagada()) continue;
            if (amistad.getUsuarioAId().equals(deuda.getUsuarioDeudorId())) aDebe.add(deuda);
            else bDebe.add(deuda);
        }
        aDebe.sort(Comparator.comparing(Deuda::getId));
        bDebe.sort(Comparator.comparing(Deuda::getId));
        for (Deuda a : aDebe) {
            for (Deuda b : bDebe) {
                BigDecimal pendienteA = a.getImporte().subtract(totalPagadoInterno(a.getId()));
                BigDecimal pendienteB = b.getImporte().subtract(totalPagadoInterno(b.getId()));
                BigDecimal cantidad = pendienteA.min(pendienteB);
                if (cantidad.signum() <= 0) continue;
                String referencia = UUID.randomUUID().toString();
                registrarCompensacion(a, cantidad, referencia, pendienteA);
                registrarCompensacion(b, cantidad, referencia, pendienteB);
            }
        }
    }

    private void registrarCompensacion(Deuda deuda, BigDecimal importe, String referencia, BigDecimal pendiente) {
        Pago pago = new Pago(importe, deuda.getId());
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
        dto.setCompartida(compartida);
        if (compartida) {
            dto.setEstado(deuda.getEstadoCompartida());
            boolean creador = usuario.getId().equals(deuda.getUsuarioId());
            boolean aceptada = "ACEPTADA".equals(dto.getEstado());
            dto.setPuedeAceptar(!creador && "PENDIENTE".equals(dto.getEstado()));
            dto.setPuedeEditar(false);
            dto.setPuedeEliminar(creador && !aceptada);
            dto.setPuedeRegistrarPago(aceptada && usuario.getId().equals(deuda.getUsuarioAcreedorId()));
        }
        return dto;
    }

    private ResponseStatusException error(HttpStatus estado, String mensaje) {
        return new ResponseStatusException(estado, mensaje);
    }

    @Transactional
    public List<DeudaDTO> dividirGasto(DividirGastoDTO datos) {

        Long usuarioId = usuarioService.bloquearUsuarioActual().getId();
        List<Long> participantes = new ArrayList<>(datos.getParticipantes());

        if (new HashSet<>(participantes).size() != participantes.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No repitas participantes");
        }

        validarPersonaExiste(datos.getPagadorId(), usuarioId);
        for (Long id : participantes) {
            validarPersonaExiste(id, usuarioId);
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
