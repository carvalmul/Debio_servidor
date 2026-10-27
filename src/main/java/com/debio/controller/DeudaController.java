package com.debio.controller;

import java.util.ArrayList;
import java.util.List;

import com.debio.dto.CrearDeudaDTO;
import com.debio.dto.DeudaDTO;
import com.debio.model.Deuda;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class DeudaController {

    private List<Deuda> deudas = new ArrayList<>();
    private Long siguienteId = 1L;

    @GetMapping("/deudas")
    public List<DeudaDTO> listarDeudas() {
        List<DeudaDTO> resultado = new ArrayList<>();

        for (Deuda deuda : deudas) {
            resultado.add(convertirADTO(deuda));
        }

        return resultado;
    }

    @GetMapping("/deudas/{id}")
    public DeudaDTO obtenerDeuda(@PathVariable Long id) {
        for (Deuda deuda : deudas) {
            if (deuda.getId().equals(id)) {
                return convertirADTO(deuda);
            }
        }

        throw new ResponseStatusException(
            HttpStatus.NOT_FOUND,
            "Deuda no encontrada"
        );
    }

    @PostMapping("/deudas")
    public DeudaDTO crearDeuda(
            @Valid @RequestBody CrearDeudaDTO datos) {

        Deuda deuda = new Deuda(
            datos.getPersonaDeudora(),
            datos.getPersonaAcreedora(),
            datos.getConcepto(),
            datos.getImporte()
        );

        deuda.setId(siguienteId);
        siguienteId++;

        deudas.add(deuda);

        return convertirADTO(deuda);
    }

    @PutMapping("/deudas/{id}")
    public DeudaDTO actualizarDeuda(
            @PathVariable Long id,
            @Valid @RequestBody Deuda deudaModificada) {

        for (Deuda deuda : deudas) {
            if (deuda.getId().equals(id)) {
                deuda.setPersonaDeudora(
                    deudaModificada.getPersonaDeudora()
                );
                deuda.setPersonaAcreedora(
                    deudaModificada.getPersonaAcreedora()
                );
                deuda.setConcepto(
                    deudaModificada.getConcepto()
                );
                deuda.setImporte(
                    deudaModificada.getImporte()
                );
                deuda.setPagada(
                    deudaModificada.isPagada()
                );

                return convertirADTO(deuda);
            }
        }

        throw new ResponseStatusException(
            HttpStatus.NOT_FOUND,
            "Deuda no encontrada"
        );
    }

    @DeleteMapping("/deudas/{id}")
    public DeudaDTO eliminarDeuda(@PathVariable Long id) {
        for (Deuda deuda : deudas) {
            if (deuda.getId().equals(id)) {
                deudas.remove(deuda);
                return convertirADTO(deuda);
            }
        }

        throw new ResponseStatusException(
            HttpStatus.NOT_FOUND,
            "Deuda no encontrada"
        );
    }

    @GetMapping("/deudas/pendientes")
    public List<DeudaDTO> listarDeudasPendientes() {
        List<DeudaDTO> resultado = new ArrayList<>();

        for (Deuda deuda : deudas) {
            if (!deuda.isPagada()) {
                resultado.add(convertirADTO(deuda));
            }
        }

        return resultado;
    }

    @GetMapping("/deudas/total-pendiente")
    public double calcularTotalPendiente() {
        double total = 0;

        for (Deuda deuda : deudas) {
            if (!deuda.isPagada()) {
                total += deuda.getImporte();
            }
        }

        return total;
    }

    @GetMapping("/deudas/total-que-debo")
    public double calcularTotalQueDebo() {
        double total = 0;

        for (Deuda deuda : deudas) {
            if (!deuda.isPagada()
                    && deuda.getPersonaDeudora()
                            .equalsIgnoreCase("Carlos")) {
                total += deuda.getImporte();
            }
        }

        return total;
    }

    private DeudaDTO convertirADTO(Deuda deuda) {
        return new DeudaDTO(
            deuda.getId(),
            deuda.getPersonaDeudora(),
            deuda.getPersonaAcreedora(),
            deuda.getConcepto(),
            deuda.getImporte(),
            deuda.isPagada()
        );
    }

}
