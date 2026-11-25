package com.debio.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

import com.debio.dto.CrearDeudaDTO;
import com.debio.dto.DeudaDTO;
import com.debio.model.Deuda;
import com.debio.model.Pago;
import com.debio.model.Persona;
import com.debio.repository.DeudaRepository;
import com.debio.repository.PagoRepository;
import com.debio.repository.PersonaRepository;

@Service
public class DeudaService {

    private final DeudaRepository deudaRepository;
    private final PagoRepository pagoRepository;
    private final PersonaRepository personaRepository;
    private final UsuarioService usuarioService;

    public DeudaService(
            DeudaRepository deudaRepository,
            PagoRepository pagoRepository,
            PersonaRepository personaRepository,
            UsuarioService usuarioService) {

        this.deudaRepository = deudaRepository;
        this.pagoRepository = pagoRepository;
        this.personaRepository = personaRepository;
        this.usuarioService = usuarioService;
    }

    public List<DeudaDTO> listarDeudas() {

        Long usuarioId = usuarioService.obtenerUsuarioActualId();

        List<DeudaDTO> resultado = new ArrayList<>();

        for (Deuda deuda : deudaRepository.findAllByUsuarioId(usuarioId)) {
            resultado.add(convertirADTO(deuda));
        }

        return resultado;
    }

    public DeudaDTO obtenerDeuda(Long id) {

        Long usuarioId = usuarioService.obtenerUsuarioActualId();

        Deuda deuda = deudaRepository
                .findByIdAndUsuarioId(id, usuarioId)
                .orElse(null);

        if (deuda != null) {
            return convertirADTO(deuda);
        }

        return null;
    }

    public DeudaDTO crearDeuda(CrearDeudaDTO datos) {

        Long usuarioId = usuarioService.obtenerUsuarioActualId();

        Persona deudor = personaRepository
                .findByIdAndUsuarioId(
                        datos.getPersonaDeudoraId(), usuarioId)
                .orElse(null);

        Persona acreedor = personaRepository
                .findByIdAndUsuarioId(
                        datos.getPersonaAcreedoraId(), usuarioId)
                .orElse(null);

        if (deudor == null || acreedor == null) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Una de las personas indicadas no existe"
            );
        }

        if (deudor.getId().equals(acreedor.getId())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Una persona no puede deberse dinero a sí misma"
            );
        }

        Deuda deuda = new Deuda(
                deudor.getId(),
                acreedor.getId(),
                datos.getConcepto(),
                datos.getImporte()
        );

        deuda.setUsuarioId(usuarioId);

        Deuda deudaGuardada = deudaRepository.save(deuda);

        return convertirADTO(deudaGuardada);
    }

    public DeudaDTO actualizarDeuda(
            Long id, CrearDeudaDTO deudaModificada) {

        Long usuarioId = usuarioService.obtenerUsuarioActualId();

        Deuda deuda = deudaRepository
                .findByIdAndUsuarioId(id, usuarioId)
                .orElse(null);

        if (deuda == null) {
            return null;
        }

        Persona deudor = personaRepository
                .findByIdAndUsuarioId(
                        deudaModificada.getPersonaDeudoraId(),
                        usuarioId)
                .orElse(null);

        Persona acreedor = personaRepository
                .findByIdAndUsuarioId(
                        deudaModificada.getPersonaAcreedoraId(),
                        usuarioId)
                .orElse(null);

        if (deudor == null || acreedor == null) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Una de las personas indicadas no existe"
            );
        }

        if (deudor.getId().equals(acreedor.getId())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Una persona no puede deberse dinero a sí misma"
            );
        }

        BigDecimal totalPagado = calcularTotalPagado(id);

        if (deudaModificada.getImporte()
                .compareTo(totalPagado) < 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El nuevo importe no puede ser inferior al total ya pagado"
            );
        }

        deuda.setPersonaDeudoraId(deudor.getId());
        deuda.setPersonaAcreedoraId(acreedor.getId());
        deuda.setConcepto(deudaModificada.getConcepto());
        deuda.setImporte(deudaModificada.getImporte());

        deuda.setPagada(
                totalPagado.compareTo(deuda.getImporte()) >= 0
        );

        Deuda deudaActualizada = deudaRepository.save(deuda);

        return convertirADTO(deudaActualizada);
    }

    @Transactional
    public DeudaDTO eliminarDeuda(Long id) {

        Long usuarioId = usuarioService.obtenerUsuarioActualId();

        Deuda deuda = deudaRepository
                .findByIdAndUsuarioId(id, usuarioId)
                .orElse(null);

        if (deuda == null) {
            return null;
        }

        DeudaDTO deudaEliminada = convertirADTO(deuda);

        pagoRepository.deleteByDeudaId(id);
        deudaRepository.deleteById(id);

        return deudaEliminada;
    }

    public BigDecimal calcularTotalQueDebo(Long personaId) {

        Long usuarioId = usuarioService.obtenerUsuarioActualId();

        validarPersonaExiste(personaId, usuarioId);

        BigDecimal total = BigDecimal.ZERO;

        for (Deuda deuda :
                deudaRepository.findAllByUsuarioId(usuarioId)) {

            if (deuda.getPersonaDeudoraId().equals(personaId)
                    && !deuda.isPagada()) {

                total = total.add(calcularImportePendiente(deuda));
            }
        }

        return total;
    }

    public BigDecimal calcularTotalQueMeDeben(Long personaId) {

        Long usuarioId = usuarioService.obtenerUsuarioActualId();

        validarPersonaExiste(personaId, usuarioId);

        BigDecimal total = BigDecimal.ZERO;

        for (Deuda deuda :
                deudaRepository.findAllByUsuarioId(usuarioId)) {

            if (deuda.getPersonaAcreedoraId().equals(personaId)
                    && !deuda.isPagada()) {

                total = total.add(calcularImportePendiente(deuda));
            }
        }

        return total;
    }

    public BigDecimal calcularSaldoNeto(Long personaId) {

        BigDecimal totalQueDebo =
                calcularTotalQueDebo(personaId);

        BigDecimal totalQueMeDeben =
                calcularTotalQueMeDeben(personaId);

        return totalQueMeDeben.subtract(totalQueDebo);
    }

    public BigDecimal calcularTotalPagado(Long deudaId) {

        Long usuarioId = usuarioService.obtenerUsuarioActualId();

        deudaRepository
                .findByIdAndUsuarioId(deudaId, usuarioId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Deuda no encontrada"
                        ));

        BigDecimal total = BigDecimal.ZERO;

        for (Pago pago : pagoRepository.findByDeudaId(deudaId)) {

            total = total.add(pago.getImporte());
        }

        return total;
    }

    private BigDecimal calcularImportePendiente(Deuda deuda) {

        BigDecimal pendiente = deuda.getImporte()
                .subtract(calcularTotalPagado(deuda.getId()));

        return pendiente.max(BigDecimal.ZERO);
    }

    private void validarPersonaExiste(
            Long personaId, Long usuarioId) {

        personaRepository
                .findByIdAndUsuarioId(personaId, usuarioId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Persona no encontrada"
                        ));
    }

    private DeudaDTO convertirADTO(Deuda deuda) {

        Long usuarioId = usuarioService.obtenerUsuarioActualId();

        Persona deudor = personaRepository
                .findByIdAndUsuarioId(
                        deuda.getPersonaDeudoraId(), usuarioId)
                .orElse(null);

        Persona acreedor = personaRepository
                .findByIdAndUsuarioId(
                        deuda.getPersonaAcreedoraId(), usuarioId)
                .orElse(null);

        if (deudor == null || acreedor == null) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "No se ha encontrado una persona asociada a la deuda"
            );
        }

        BigDecimal totalPagado =
                calcularTotalPagado(deuda.getId());

        BigDecimal importePendiente = deuda.getImporte()
                .subtract(totalPagado)
                .max(BigDecimal.ZERO);

        return new DeudaDTO(
                deuda.getId(),
                deuda.getPersonaDeudoraId(),
                deuda.getPersonaAcreedoraId(),
                deudor.getNombre(),
                acreedor.getNombre(),
                deuda.getConcepto(),
                deuda.getImporte(),
                deuda.isPagada(),
                totalPagado,
                importePendiente
        );
    }
}