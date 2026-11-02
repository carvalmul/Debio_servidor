package com.debio.controller;

import java.util.List;

import com.debio.dto.CrearDeudaDTO;
import com.debio.dto.DeudaDTO;
import com.debio.model.Deuda;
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
            @Valid @RequestBody Deuda deudaModificada) {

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
    public double calcularTotalQueDebo(@RequestParam String persona) {
        return deudaService.calcularTotalQueDebo(persona);
    }

    // CALCULAR TOTAL QUE ME DEBEN

    @GetMapping("/deudas/total-que-me-deben")
    public double calcularTotalQueMeDeben(@RequestParam String persona) {
        return deudaService.calcularTotalQueMeDeben(persona);
    }

    // CALCULAR SALDO NETO

    @GetMapping("/deudas/saldo-neto")
    public double calcularSaldoNeto(@RequestParam String persona) {
        return deudaService.calcularSaldoNeto(persona);
    }
}
