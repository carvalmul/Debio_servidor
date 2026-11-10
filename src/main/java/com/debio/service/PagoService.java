package com.debio.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import com.debio.model.Pago;
import com.debio.model.Deuda;
import com.debio.repository.PagoRepository;
import com.debio.repository.DeudaRepository;
import com.debio.dto.PagoDTO;
import java.util.ArrayList;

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
    public PagoDTO registrarPago(double importe, Long deudaId) {

        Deuda deuda = deudaRepository.buscarPorId(deudaId);

        if (deuda == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Deuda no encontrada");
        }

        if (importe <= 0) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "El importe debe ser positivo");
        }

        if (deuda.isPagada()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Esta deuda ya está pagada");
        }

        double totalPagado = calcularTotalPagado(deudaId);
        double pendiente = deuda.getImporte() - totalPagado;

        if (importe > pendiente) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "El pago supera el importe pendiente");
        }

        Pago pago = new Pago(importe, deudaId);
        pagoRepository.guardar(pago);

        // Comprobar si la deuda se ha pagado completamente
        if (importe == pendiente) {
            deuda.setPagada(true);
        }

        return convertirADTO(pago);
    }

    // CONSULTAR LOS PAGOS DE UNA DEUDA
    public List<PagoDTO> buscarPagosPorDeuda(Long deudaId) {
        Deuda deuda = deudaRepository.buscarPorId(deudaId);

        if (deuda == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Deuda no encontrada");
        }

        List<Pago> pagos = pagoRepository.buscarPorDeudaId(deudaId);
        List<PagoDTO> resultado = new ArrayList<>();
        for (Pago pago : pagos) {
            resultado.add(convertirADTO(pago));
        }
        return resultado;
    }

    // CALCULAR EL TOTAL PAGADO
    public double calcularTotalPagado(Long deudaId) {
        double total = 0;

        List<Pago> pagos = pagoRepository.buscarPorDeudaId(deudaId);

        for (Pago pago : pagos) {
            total += pago.getImporte();
        }

        return total;
    }

    // ACTUALIZAR UN PAGO
    public PagoDTO actualizarPago(Long deudaId, Long pagoId, double nuevoImporte) {

        Pago pago = pagoRepository.buscarPorId(pagoId);

        if (pago == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Pago no encontrado");
        }

        if (!pago.getDeudaId().equals(deudaId)) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "El pago no pertenece a esta deuda");
        }

        if (nuevoImporte <= 0) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "El importe debe ser positivo");
        }

        double totalPagado = calcularTotalPagado(pago.getDeudaId());

        double pendienteSinEstePago = totalPagado - pago.getImporte();

        Deuda deuda = deudaRepository.buscarPorId(pago.getDeudaId());

        if (deuda == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Deuda no encontrada");
        }

        double importeDisponible =
            deuda.getImporte() - pendienteSinEstePago;

        if (nuevoImporte > importeDisponible) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "El nuevo importe supera lo que queda pendiente");
        }

        pago.setImporte(nuevoImporte);

        actualizarEstadoDeuda(pago.getDeudaId());

        return convertirADTO(pago);
    }

    // ELIMINAR UN PAGO
    public PagoDTO eliminarPago(Long deudaId, Long pagoId) {
        Pago pago = pagoRepository.buscarPorId(pagoId);

        if (pago == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Pago no encontrado");
        }

        if (!pago.getDeudaId().equals(deudaId)) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "El pago no pertenece a esta deuda");
        }

        pagoRepository.eliminar(pagoId);
        actualizarEstadoDeuda(deudaId);
        return convertirADTO(pago);
    }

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

        Deuda deuda = deudaRepository.buscarPorId(deudaId);

        if (deuda == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Deuda no encontrada");
        }

        double totalPagado = calcularTotalPagado(deudaId);

        deuda.setPagada(totalPagado >= deuda.getImporte());
    }
    
}
