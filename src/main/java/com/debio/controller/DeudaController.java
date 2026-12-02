
package com.debio.controller;

import java.math.BigDecimal;
import java.util.List;

import com.debio.dto.CrearDeudaDTO;
import com.debio.dto.DividirGastoDTO;
import com.debio.dto.DeudaDTO;
import com.debio.service.DeudaService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class DeudaController {

    private final DeudaService deudaService;

    // INYECCIÓN DE DEPENDENCIAS

    public DeudaController(DeudaService deudaService) {
        this.deudaService = deudaService;
    }

    // LISTAR TODAS LAS DEUDAS

    @GetMapping("/deudas")
    public List<DeudaDTO> listarDeudas() {
        return deudaService.listarDeudas();
    }

    // OBTENER UNA DEUDA POR ID

    @GetMapping("/deudas/{id}")
    public DeudaDTO obtenerDeuda(@PathVariable Long id) {
        DeudaDTO deuda = deudaService.obtenerDeuda(id);

        if (deuda == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Deuda no encontrada"
            );
        }

        return deuda;
    }

    // CREAR UNA DEUDA

    @PostMapping("/deudas")
    public DeudaDTO crearDeuda(
            @Valid @RequestBody CrearDeudaDTO datos) {
        return deudaService.crearDeuda(datos);
    }

    // ACTUALIZAR UNA DEUDA

    @PutMapping("/deudas/{id}")
    public DeudaDTO actualizarDeuda(
            @PathVariable Long id,
            @Valid @RequestBody CrearDeudaDTO deudaModificada) {

        DeudaDTO deuda = deudaService.actualizarDeuda(id, deudaModificada);

        if (deuda == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Deuda no encontrada"
            );
        }

        return deuda;
    }

    // ELIMINAR UNA DEUDA

    @DeleteMapping("/deudas/{id}")
    public DeudaDTO eliminarDeuda(@PathVariable Long id) {
        DeudaDTO deuda = deudaService.eliminarDeuda(id);

        if (deuda == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Deuda no encontrada"
            );
        }

        return deuda;
    }

    // CALCULAR TOTAL QUE DEBO

    @GetMapping("/deudas/total-que-debo")
    public BigDecimal calcularTotalQueDebo(@RequestParam Long personaId) {
        return deudaService.calcularTotalQueDebo(personaId);
    }

    // CALCULAR TOTAL QUE ME DEBEN

    @GetMapping("/deudas/total-que-me-deben")
    public BigDecimal calcularTotalQueMeDeben(@RequestParam Long personaId) {
        return deudaService.calcularTotalQueMeDeben(personaId);
    }

    // CALCULAR SALDO NETO

    @GetMapping("/deudas/saldo-neto")
    public BigDecimal calcularSaldoNeto(@RequestParam Long personaId) {
        return deudaService.calcularSaldoNeto(personaId);
    }

    @PostMapping("/deudas/compensar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void compensarPendientes() {
        deudaService.compensarPendientes();
    }

    // DIVIDIR UN GASTO ENTRE VARIAS PERSONAS

    @PostMapping("/deudas/dividir")
    @ResponseStatus(HttpStatus.CREATED)
    public List<DeudaDTO> dividirGasto(@Valid @RequestBody DividirGastoDTO datos) {
        return deudaService.dividirGasto(datos);
    }


    @PostMapping("/deudas/{id}/solicitar-edicion")
    public DeudaDTO solicitarEdicion(@PathVariable Long id, @Valid @RequestBody CrearDeudaDTO datos) {
        return deudaService.solicitarCambio(id, datos, false);
    }

    @PostMapping("/deudas/{id}/solicitar-eliminacion")
    public DeudaDTO solicitarEliminacion(@PathVariable Long id) {
        return deudaService.solicitarCambio(id, null, true);
    }

    @PostMapping("/deudas/{id}/solicitar-pago")
    public DeudaDTO solicitarPago(@PathVariable Long id, @RequestParam BigDecimal importe) {
        return deudaService.solicitarPago(id, importe);
    }

    @PostMapping("/deudas/{id}/responder-cambio")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void responderCambio(@PathVariable Long id, @RequestParam Long revision, @RequestParam String accion) {
        deudaService.responderCambio(id, revision, accion);
    }

    @PostMapping("/deudas/{id}/aceptar")
    public DeudaDTO aceptar(@PathVariable Long id, @RequestParam(required = false) Long revision) {
        return deudaService.responderDeuda(id, true, revision);
    }

    @PostMapping("/deudas/{id}/rechazar")
    public DeudaDTO rechazar(@PathVariable Long id) {
        return deudaService.responderDeuda(id, false, null);
    }
}
