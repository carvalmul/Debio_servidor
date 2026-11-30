package com.debio.controller;

import java.util.List;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import com.debio.dto.AmistadDTO;
import com.debio.dto.CorreoDTO;
import com.debio.service.AmistadService;

@RestController
@RequestMapping("/amistades")
public class AmistadController {
    private final AmistadService amistadService;

    public AmistadController(AmistadService amistadService) {
        this.amistadService = amistadService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void solicitar(@Valid @RequestBody CorreoDTO datos) {
        amistadService.solicitar(datos.getEmail());
    }

    @GetMapping
    public List<AmistadDTO> listar() {
        return amistadService.listar();
    }

    @PostMapping("/{id}/aceptar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void aceptar(@PathVariable Long id) {
        amistadService.aceptar(id);
    }

    @PostMapping("/{id}/vincular-contacto")
    public int vincularContacto(@PathVariable Long id, @RequestParam Long personaId) {
        return amistadService.vincularContacto(id, personaId);
    }

    @PostMapping("/{id}/separar-contacto-anterior")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void separarContactoAnterior(@PathVariable Long id) {
        amistadService.separarContactoAnterior(id);
    }

    @PostMapping("/deudas/{id}/compartir")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void compartirExistente(@PathVariable Long id) {
        amistadService.compartirExistente(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelar(@PathVariable Long id) {
        amistadService.cancelar(id);
    }
}
