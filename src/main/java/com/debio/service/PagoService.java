package com.debio.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import com.debio.model.Pago;
import com.debio.model.Deuda;
import com.debio.repository.PagoRepository;
import com.debio.repository.DeudaRepository;
import com.debio.dto.PagoDTO;

@Service
public class PagoService {

    private final PagoRepository pagoRepository;
    private final DeudaRepository deudaRepository;
    private final UsuarioService usuarioService;

    public PagoService(
            PagoRepository pagoRepository,
            DeudaRepository deudaRepository,
            UsuarioService usuarioService) {

        this.pagoRepository = pagoRepository;
        this.deudaRepository = deudaRepository;
        this.usuarioService = usuarioService;
    }

    @Transactional
    public PagoDTO registrarPago(
            BigDecimal importe, Long deudaId) {

        Deuda deuda = obtenerDeudaPropia(deudaId);

        validarImporte(importe);

        if (deuda.isPagada()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Esta deuda ya está pagada"
            );
        }

        BigDecimal totalPagado =
                calcularTotalPagado(deudaId);

        BigDecimal pendiente =
                deuda.getImporte().subtract(totalPagado);

        if (importe.compareTo(pendiente) > 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El pago supera el importe pendiente"
            );
        }

        Pago pago = new Pago(importe, deudaId);

        Pago pagoGuardado = pagoRepository.save(pago);

        actualizarEstadoDeuda(deudaId);

        return convertirADTO(pagoGuardado);
    }

    public List<PagoDTO> buscarPagosPorDeuda(Long deudaId) {

        obtenerDeudaPropia(deudaId);

        List<Pago> pagos =
                pagoRepository.findByDeudaId(deudaId);

        List<PagoDTO> resultado = new ArrayList<>();

        for (Pago pago : pagos) {
            resultado.add(convertirADTO(pago));
        }

        return resultado;
    }

    public BigDecimal calcularTotalPagado(Long deudaId) {

        obtenerDeudaPropia(deudaId);

        BigDecimal total = BigDecimal.ZERO;

        for (Pago pago : pagoRepository.findByDeudaId(deudaId)) {

            total = total.add(pago.getImporte());
        }

        return total;
    }

    @Transactional
    public PagoDTO actualizarPago(
            Long deudaId,
            Long pagoId,
            BigDecimal nuevoImporte) {

        Deuda deuda = obtenerDeudaPropia(deudaId);

        Pago pago = obtenerPagoPropio(deudaId, pagoId);

        validarImporte(nuevoImporte);

        BigDecimal totalPagado =
                calcularTotalPagado(deudaId);

        BigDecimal totalSinEstePago =
                totalPagado.subtract(pago.getImporte());

        BigDecimal importeDisponible =
                deuda.getImporte().subtract(totalSinEstePago);

        if (nuevoImporte.compareTo(importeDisponible) > 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El nuevo importe supera lo que queda pendiente"
            );
        }

        pago.setImporte(nuevoImporte);

        Pago pagoActualizado = pagoRepository.save(pago);

        actualizarEstadoDeuda(deudaId);

        return convertirADTO(pagoActualizado);
    }

    @Transactional
    public PagoDTO eliminarPago(Long deudaId, Long pagoId) {

        obtenerDeudaPropia(deudaId);

        Pago pago = obtenerPagoPropio(deudaId, pagoId);

        PagoDTO pagoEliminado = convertirADTO(pago);

        pagoRepository.deleteById(pagoId);

        actualizarEstadoDeuda(deudaId);

        return pagoEliminado;
    }

    public PagoDTO convertirADTO(Pago pago) {

        return new PagoDTO(
                pago.getId(),
                pago.getImporte(),
                pago.getFecha(),
                pago.getDeudaId()
        );
    }

    private void actualizarEstadoDeuda(Long deudaId) {

        Deuda deuda = obtenerDeudaPropia(deudaId);

        BigDecimal totalPagado =
                calcularTotalPagado(deudaId);

        deuda.setPagada(
                totalPagado.compareTo(deuda.getImporte()) >= 0
        );

        deudaRepository.save(deuda);
    }

    private Deuda obtenerDeudaPropia(Long deudaId) {

        Long usuarioId =
                usuarioService.obtenerUsuarioActualId();

        return deudaRepository
                .findByIdAndUsuarioId(deudaId, usuarioId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Deuda no encontrada"
                        ));
    }

    private Pago obtenerPagoPropio(
            Long deudaId, Long pagoId) {

        Pago pago = pagoRepository.findById(pagoId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Pago no encontrado"
                        ));

        Long usuarioId =
                usuarioService.obtenerUsuarioActualId();

        deudaRepository
                .findByIdAndUsuarioId(
                        pago.getDeudaId(), usuarioId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Pago no encontrado"
                        ));

        if (!pago.getDeudaId().equals(deudaId)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El pago no pertenece a esta deuda"
            );
        }

        return pago;
    }

    private void validarImporte(BigDecimal importe) {

        if (importe == null
                || importe.compareTo(BigDecimal.ZERO) <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El importe debe ser positivo"
            );
        }

        if (importe.scale() > 2) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El importe no puede tener más de dos decimales"
            );
        }

        if ((long) importe.precision() - importe.scale() > 17) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El importe supera el máximo permitido"
            );
        }
    }
}