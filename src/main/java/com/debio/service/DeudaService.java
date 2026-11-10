package com.debio.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.debio.dto.CrearDeudaDTO;
import com.debio.dto.DeudaDTO;
import com.debio.model.Deuda;
import com.debio.repository.DeudaRepository;
import com.debio.model.Pago;
import com.debio.repository.PagoRepository;

@Service
public class DeudaService {

    private final DeudaRepository deudaRepository;
    private final PagoRepository pagoRepository;

    // INYECCIÓN DE DEPENDENCIAS

    public DeudaService(DeudaRepository deudaRepository, PagoRepository pagoRepository) {
        this.deudaRepository = deudaRepository;
        this.pagoRepository = pagoRepository;
    }

    // LISTAR TODAS LAS DEUDAS

    public List<DeudaDTO> listarDeudas() {
        List<DeudaDTO> resultado = new ArrayList<>();

        for (Deuda deuda : deudaRepository.buscarTodas()) {
            resultado.add(convertirADTO(deuda));
        }

        return resultado;
    }

    // OBTENER UNA DEUDA POR ID

    public DeudaDTO obtenerDeuda(Long id) {
        Deuda deuda = deudaRepository.buscarPorId(id);

        if (deuda != null) {
            return convertirADTO(deuda);
        }

        return null;
    }

    // CREAR UNA DEUDA

    public DeudaDTO crearDeuda(CrearDeudaDTO datos) {
        Deuda deuda = new Deuda(
            datos.getPersonaDeudora(),
            datos.getPersonaAcreedora(),
            datos.getConcepto(),
            datos.getImporte()
        );

        deudaRepository.guardar(deuda);

        return convertirADTO(deuda);
    }

    // ACTUALIZAR UNA DEUDA

    public DeudaDTO actualizarDeuda(Long id, CrearDeudaDTO deudaModificada) {
        Deuda deuda = deudaRepository.buscarPorId(id);

        if (deuda != null) {
            double totalPagado = calcularTotalPagado(id);

            if (deudaModificada.getImporte() < totalPagado) {
                throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El nuevo importe no puede ser inferior al total ya pagado"
                );
            }

            deuda.setPersonaDeudora(deudaModificada.getPersonaDeudora());
            deuda.setPersonaAcreedora(deudaModificada.getPersonaAcreedora());
            deuda.setConcepto(deudaModificada.getConcepto());
            deuda.setImporte(deudaModificada.getImporte());

            deuda.setPagada(totalPagado >= deuda.getImporte());

            return convertirADTO(deuda);
        }

        return null;
    }

    // ELIMINAR UNA DEUDA

    public DeudaDTO eliminarDeuda(Long id) {
        Deuda deuda = deudaRepository.buscarPorId(id);

        if (deuda != null) {
            DeudaDTO deudaEliminada = convertirADTO(deuda);
            pagoRepository.eliminarPorDeudaId(id);
            deudaRepository.eliminar(id);
            return deudaEliminada;
        }

        return null;
    }

    // CALCULAR TOTAL QUE DEBO

    public double calcularTotalQueDebo(String persona) {
        double total = 0;

        for (Deuda deuda : deudaRepository.buscarTodas()) {
            if (deuda.getPersonaDeudora().equalsIgnoreCase(persona)
                    && !deuda.isPagada()) {
                total += calcularImportePendiente(deuda);
            }
        }

        return total;
    }

    // CALCULAR TOTAL QUE ME DEBEN

    public double calcularTotalQueMeDeben(String persona) {
        double total = 0;

        for (Deuda deuda : deudaRepository.buscarTodas()) {
            if (deuda.getPersonaAcreedora().equalsIgnoreCase(persona)
                    && !deuda.isPagada()) {
                total += calcularImportePendiente(deuda);
            }
        }

        return total;
    }

    // CALCULAR SALDO NETO

    public double calcularSaldoNeto(String persona) {
        double totalQueDebo = calcularTotalQueDebo(persona);
        double totalQueMeDeben = calcularTotalQueMeDeben(persona);

        return totalQueMeDeben - totalQueDebo;
    }

    // CONVERTIR DEUDA A DTO

    private DeudaDTO convertirADTO(Deuda deuda) {
        double totalPagado = calcularTotalPagado(deuda.getId());
        double importePendiente = deuda.getImporte() - totalPagado;
        return new DeudaDTO(
            deuda.getId(),
            deuda.getPersonaDeudora(),
            deuda.getPersonaAcreedora(),
            deuda.getConcepto(),
            deuda.getImporte(),
            deuda.isPagada(),
            totalPagado,
            importePendiente
        );
    }


    public double calcularTotalPagado(Long deudaId) {
        double total = 0;

        List<Pago> pagos = pagoRepository.buscarPorDeudaId(deudaId);

        for (Pago pago : pagos) {
            total += pago.getImporte();
        }

        return total;
    }

    private double calcularImportePendiente(Deuda deuda) {
        double pendiente = deuda.getImporte() - calcularTotalPagado(deuda.getId());
        return Math.max(0, pendiente);
    }

}
