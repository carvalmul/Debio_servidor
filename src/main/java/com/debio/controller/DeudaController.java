package com.debio.controller;

import com.debio.model.Deuda;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.ArrayList;
import java.util.List;

// validaciones
import jakarta.validation.Valid;

// errores
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.ResponseEntity;

@RestController
public class DeudaController {

    private List<Deuda> deudas = new ArrayList<>();
    private Long siguienteId = 1L;

    @GetMapping("/deudas")
    public List<Deuda> listarDeudas() {
        return deudas;
    }

    @PostMapping("/deudas")
    public Deuda anadirDeuda(@Valid @RequestBody Deuda deuda) {
        deuda.setId(siguienteId);
        siguienteId++;

        deudas.add(deuda);

        return deuda;
    }

    @GetMapping("/deudas/{id}")
    public Deuda buscarDeuda(@PathVariable Long id) {
        for (Deuda deuda : deudas) {
            if (deuda.getId().equals(id)) {
                return deuda;
            }
        }

        throw new ResponseStatusException(
            HttpStatus.NOT_FOUND,
            "Deuda no encontrada"
        );
    }

    @PutMapping("/deudas/{id}")
    public Deuda modificarDeuda(@PathVariable Long id, @Valid @RequestBody Deuda deudaModificada) {
        for (Deuda deuda : deudas) {
            if (deuda.getId().equals(id)) {
                deuda.setPersonaDeudora(deudaModificada.getPersonaDeudora());
                deuda.setPersonaAcreedora(deudaModificada.getPersonaAcreedora());
                deuda.setConcepto(deudaModificada.getConcepto());
                deuda.setImporte(deudaModificada.getImporte());

                return deuda;
            }
        }

        throw new ResponseStatusException(
            HttpStatus.NOT_FOUND,
            "Deuda no encontrada"
        );
    }

    @DeleteMapping("/deudas/{id}")
    public Deuda eliminarDeuda(@PathVariable Long id) {
        for (Deuda deuda : deudas) {
            if (deuda.getId().equals(id)) {
                deudas.remove(deuda);
                return deuda;
            }
        }

        throw new ResponseStatusException(
            HttpStatus.NOT_FOUND,
            "Deuda no encontrada"
        );
    }

}
