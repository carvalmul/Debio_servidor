package com.debio.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;

import com.debio.model.Pago;
import com.debio.repository.DeudaRepository;
import com.debio.service.PagoService;
import com.debio.dto.PagoDTO;

@RestController
@RequestMapping("/deudas/{deudaId}/pagos")
public class PagoController {

    private final PagoService pagoService;
    private final DeudaRepository deudaRepository;

    // INYECCIÓN DE DEPENDENCIAS
    public PagoController(PagoService pagoService,
                          DeudaRepository deudaRepository) {
        this.pagoService = pagoService;
        this.deudaRepository = deudaRepository;
    }

    // REGISTRAR UN PAGO
    @PostMapping
    public PagoDTO registrarPago(@PathVariable Long deudaId, @RequestParam double importe) {
        return pagoService.registrarPago(importe, deudaId);
    }

    // CONSULTAR LOS PAGOS DE UNA DEUDA
    @GetMapping
    public List<PagoDTO> listarPagos(@PathVariable Long deudaId) {
        if (deudaRepository.buscarPorId(deudaId) == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Deuda no encontrada");
        }

        return pagoService.buscarPagosPorDeuda(deudaId);
    }

    // ACTUALIZAR UN PAGO
    @PutMapping("/{pagoId}")
    public Pago actualizarPago(@PathVariable Long deudaId,
                            @PathVariable Long pagoId,
                            @RequestParam double importe) {
        return pagoService.actualizarPago(deudaId, pagoId, importe);
    }

    // ELIMINAR UN PAGO
    @DeleteMapping("/{pagoId}")
    public Pago eliminarPago(@PathVariable Long deudaId, @PathVariable Long pagoId) {
        return pagoService.eliminarPago(deudaId, pagoId);
    }

}
