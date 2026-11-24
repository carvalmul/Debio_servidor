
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
import com.debio.repository.DeudaRepository;
import com.debio.model.Pago;
import com.debio.repository.PagoRepository;
import com.debio.model.Persona;
import com.debio.repository.PersonaRepository;

@Service
public class DeudaService {

    private final DeudaRepository deudaRepository;
    private final PagoRepository pagoRepository;
    private final PersonaRepository personaRepository;

    // INYECCIÓN DE DEPENDENCIAS

    public DeudaService(DeudaRepository deudaRepository, PagoRepository pagoRepository, PersonaRepository personaRepository) {
        this.deudaRepository = deudaRepository;
        this.pagoRepository = pagoRepository;
        this.personaRepository = personaRepository;
    }

    // LISTAR TODAS LAS DEUDAS

    public List<DeudaDTO> listarDeudas() {
        List<DeudaDTO> resultado = new ArrayList<>();

        for (Deuda deuda : deudaRepository.findAll()) {
            resultado.add(convertirADTO(deuda));
        }

        return resultado;
    }

    // OBTENER UNA DEUDA POR ID

    public DeudaDTO obtenerDeuda(Long id) {
        Deuda deuda = deudaRepository.findById(id).orElse(null);

        if (deuda != null) {
            return convertirADTO(deuda);
        }

        return null;
    }

    // CREAR UNA DEUDA

    public DeudaDTO crearDeuda(CrearDeudaDTO datos) {
        // Buscar al deudor
        Persona deudor = personaRepository.findById(
            datos.getPersonaDeudoraId()
        ).orElse(null);

        // Buscar al acreedor
        Persona acreedor = personaRepository.findById(
            datos.getPersonaAcreedoraId()
        ).orElse(null);

        // Comprobar que ambas personas existen
        if (deudor == null || acreedor == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Una de las personas indicadas no existe"
            );
        }

        // Comprobar que no sean la misma persona
        if (deudor.getId().equals(acreedor.getId())) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Una persona no puede deberse dinero a sí misma"
            );
        }

        // Crear la deuda
        Deuda deuda = new Deuda(
            deudor.getId(),
            acreedor.getId(),
            datos.getConcepto(),
            datos.getImporte()
        );

        Deuda deudaGuardada = deudaRepository.save(deuda);

        return convertirADTO(deudaGuardada);
    }

    // ACTUALIZAR UNA DEUDA

    public DeudaDTO actualizarDeuda(Long id, CrearDeudaDTO deudaModificada) {
        Deuda deuda = deudaRepository.findById(id).orElse(null);

        if (deuda != null) {
            // Buscar al deudor y al acreedor
            Persona deudor = personaRepository.findById(
                deudaModificada.getPersonaDeudoraId()
            ).orElse(null);

            Persona acreedor = personaRepository.findById(
                deudaModificada.getPersonaAcreedoraId()
            ).orElse(null);

            // Comprobar que ambas personas existen
            if (deudor == null || acreedor == null) {
                throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Una de las personas indicadas no existe"
                );
            }

            // Comprobar que no sean la misma persona
            if (deudor.getId().equals(acreedor.getId())) {
                throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Una persona no puede deberse dinero a sí misma"
                );
            }

            // Comprobar que el importe no sea inferior a lo pagado
            BigDecimal totalPagado = calcularTotalPagado(id);

            if (deudaModificada.getImporte().compareTo(totalPagado) < 0) {
                throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El nuevo importe no puede ser inferior al total ya pagado"
                );
            }

            // Actualizar los datos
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

        return null;
    }

    // ELIMINAR UNA DEUDA

    @Transactional
    public DeudaDTO eliminarDeuda(Long id) {
        Deuda deuda = deudaRepository.findById(id).orElse(null);

        if (deuda != null) {
            DeudaDTO deudaEliminada = convertirADTO(deuda);

            pagoRepository.deleteByDeudaId(id);
            deudaRepository.deleteById(id);

            return deudaEliminada;
        }

        return null;
    }

    // CALCULAR TOTAL QUE DEBO

    public BigDecimal calcularTotalQueDebo(Long personaId) {
        validarPersonaExiste(personaId);

        BigDecimal total = BigDecimal.ZERO;

        for (Deuda deuda : deudaRepository.findAll()) {
            if (deuda.getPersonaDeudoraId().equals(personaId)
                    && !deuda.isPagada()) {
                total = total.add(calcularImportePendiente(deuda));
            }
        }

        return total;
    }

    // CALCULAR TOTAL QUE ME DEBEN

    public BigDecimal calcularTotalQueMeDeben(Long personaId) {
        validarPersonaExiste(personaId);

        BigDecimal total = BigDecimal.ZERO;

        for (Deuda deuda : deudaRepository.findAll()) {
            if (deuda.getPersonaAcreedoraId().equals(personaId)
                    && !deuda.isPagada()) {
                total = total.add(calcularImportePendiente(deuda));
            }
        }

        return total;
    }

    // CALCULAR SALDO NETO

    public BigDecimal calcularSaldoNeto(Long personaId) {
        validarPersonaExiste(personaId);

        BigDecimal totalQueDebo = calcularTotalQueDebo(personaId);
        BigDecimal totalQueMeDeben = calcularTotalQueMeDeben(personaId);

        return totalQueMeDeben.subtract(totalQueDebo);
    }

    // CALCULAR TOTAL PAGADO

    public BigDecimal calcularTotalPagado(Long deudaId) {
        BigDecimal total = BigDecimal.ZERO;

        List<Pago> pagos = pagoRepository.findByDeudaId(deudaId);

        for (Pago pago : pagos) {
            total = total.add(pago.getImporte());
        }

        return total;
    }

    // CALCULAR IMPORTE PENDIENTE

    private BigDecimal calcularImportePendiente(Deuda deuda) {
        BigDecimal pendiente = deuda.getImporte().subtract(
            calcularTotalPagado(deuda.getId())
        );

        return pendiente.max(BigDecimal.ZERO);
    }

    private void validarPersonaExiste(Long personaId) {
        Persona persona = personaRepository.findById(personaId).orElse(null);

        if (persona == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Persona no encontrada"
            );
        }
    }

    // CONVERTIR DEUDA A DTO

    private DeudaDTO convertirADTO(Deuda deuda) {

        Persona deudor = personaRepository.findById(
            deuda.getPersonaDeudoraId()
        ).orElse(null);

        Persona acreedor = personaRepository.findById(
            deuda.getPersonaAcreedoraId()
        ).orElse(null);

        if (deudor == null || acreedor == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "No se ha encontrado una persona asociada a la deuda"
            );
        }

        BigDecimal totalPagado = calcularTotalPagado(deuda.getId());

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
