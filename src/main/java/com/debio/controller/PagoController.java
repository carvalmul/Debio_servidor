
package com.debio.controller;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;

import com.debio.service.PagoService;
import com.debio.dto.PagoDTO;

@RestController
@RequestMapping("/deudas/{deudaId}/pagos")
public class PagoController {

    private final PagoService pagoService;

    // INYECCIÓN DE DEPENDENCIAS
    public PagoController(PagoService pagoService) {
        this.pagoService = pagoService;
    }

    // REGISTRAR UN PAGO
    @PostMapping
    public PagoDTO registrarPago(@PathVariable Long deudaId,
                                 @RequestParam BigDecimal importe) {
        return pagoService.registrarPago(importe, deudaId);
    }

    // CONSULTAR LOS PAGOS DE UNA DEUDA
    @GetMapping
    public List<PagoDTO> listarPagos(@PathVariable Long deudaId) {
        return pagoService.buscarPagosPorDeuda(deudaId);
    }

    // ACTUALIZAR UN PAGO
    @PutMapping("/{pagoId}")
    public PagoDTO actualizarPago(@PathVariable Long deudaId,
                                  @PathVariable Long pagoId,
                                  @RequestParam BigDecimal importe) {
        return pagoService.actualizarPago(deudaId, pagoId, importe);
    }

    // ELIMINAR UN PAGO
    @DeleteMapping("/{pagoId}")
    public PagoDTO eliminarPago(@PathVariable Long deudaId,
                                @PathVariable Long pagoId) {
        return pagoService.eliminarPago(deudaId, pagoId);
    }

}
