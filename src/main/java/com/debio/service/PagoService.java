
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

    // INYECCIÓN DE DEPENDENCIAS
    public PagoService(PagoRepository pagoRepository,
                       DeudaRepository deudaRepository) {
        this.pagoRepository = pagoRepository;
        this.deudaRepository = deudaRepository;
    }

    // REGISTRAR UN PAGO
    @Transactional
    public PagoDTO registrarPago(BigDecimal importe, Long deudaId) {

        Deuda deuda = deudaRepository.findById(deudaId).orElse(null);

        if (deuda == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Deuda no encontrada");
        }

        validarImporte(importe);

        if (deuda.isPagada()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Esta deuda ya está pagada");
        }

        BigDecimal totalPagado = calcularTotalPagado(deudaId);

        BigDecimal pendiente = deuda.getImporte().subtract(totalPagado);

        if (importe.compareTo(pendiente) > 0) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "El pago supera el importe pendiente");
        }

        Pago pago = new Pago(importe, deudaId);

        Pago pagoGuardado = pagoRepository.save(pago);

        actualizarEstadoDeuda(deudaId);

        return convertirADTO(pagoGuardado);
    }

    // CONSULTAR LOS PAGOS DE UNA DEUDA
    public List<PagoDTO> buscarPagosPorDeuda(Long deudaId) {
        Deuda deuda = deudaRepository.findById(deudaId).orElse(null);

        if (deuda == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Deuda no encontrada");
        }

        List<Pago> pagos = pagoRepository.findByDeudaId(deudaId);
        List<PagoDTO> resultado = new ArrayList<>();

        for (Pago pago : pagos) {
            resultado.add(convertirADTO(pago));
        }

        return resultado;
    }

    // CALCULAR EL TOTAL PAGADO
    public BigDecimal calcularTotalPagado(Long deudaId) {
        BigDecimal total = BigDecimal.ZERO;

        List<Pago> pagos = pagoRepository.findByDeudaId(deudaId);

        for (Pago pago : pagos) {
            total = total.add(pago.getImporte());
        }

        return total;
    }

    // ACTUALIZAR UN PAGO
    @Transactional
    public PagoDTO actualizarPago(Long deudaId, Long pagoId, BigDecimal nuevoImporte) {

        Pago pago = pagoRepository.findById(pagoId).orElse(null);

        if (pago == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Pago no encontrado");
        }

        if (!pago.getDeudaId().equals(deudaId)) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "El pago no pertenece a esta deuda");
        }

        validarImporte(nuevoImporte);

        BigDecimal totalPagado = calcularTotalPagado(pago.getDeudaId());

        BigDecimal totalSinEstePago = totalPagado.subtract(pago.getImporte());

        Deuda deuda = deudaRepository.findById(
            pago.getDeudaId()
        ).orElse(null);

        if (deuda == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Deuda no encontrada");
        }

        BigDecimal importeDisponible =
            deuda.getImporte().subtract(totalSinEstePago);

        if (nuevoImporte.compareTo(importeDisponible) > 0) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "El nuevo importe supera lo que queda pendiente");
        }

        pago.setImporte(nuevoImporte);

        Pago pagoActualizado = pagoRepository.save(pago);

        actualizarEstadoDeuda(pagoActualizado.getDeudaId());

        return convertirADTO(pagoActualizado);
    }

    // ELIMINAR UN PAGO
    @Transactional
    public PagoDTO eliminarPago(Long deudaId, Long pagoId) {
        Pago pago = pagoRepository.findById(pagoId).orElse(null);

        if (pago == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Pago no encontrado");
        }

        if (!pago.getDeudaId().equals(deudaId)) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "El pago no pertenece a esta deuda");
        }

        PagoDTO pagoEliminado = convertirADTO(pago);

        pagoRepository.deleteById(pagoId);

        actualizarEstadoDeuda(deudaId);

        return pagoEliminado;
    }

    // CONVERTIR PAGO A DTO
    public PagoDTO convertirADTO(Pago pago) {
        return new PagoDTO(
            pago.getId(),
            pago.getImporte(),
            pago.getFecha(),
            pago.getDeudaId()
        );
    }

    // ACTUALIZAR EL ESTADO DE LA DEUDA
    private void actualizarEstadoDeuda(Long deudaId) {

        Deuda deuda = deudaRepository.findById(deudaId).orElse(null);

        if (deuda == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Deuda no encontrada");
        }

        BigDecimal totalPagado = calcularTotalPagado(deudaId);

        deuda.setPagada(
            totalPagado.compareTo(deuda.getImporte()) >= 0
        );

        deudaRepository.save(deuda);
    }

    // VALIDAR IMPORTE
    private void validarImporte(BigDecimal importe) {

        if (importe == null || importe.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "El importe debe ser positivo");
        }

        if (importe.scale() > 2) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "El importe no puede tener más de dos decimales");
        }

        if ((long) importe.precision() - importe.scale() > 17) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "El importe supera el máximo permitido");
        }
    }
}
