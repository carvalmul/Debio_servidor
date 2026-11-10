package com.debio.repository;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Repository;

import com.debio.model.Pago;

@Repository
public class PagoRepository {

    private List<Pago> pagos = new ArrayList<>();
    private Long siguienteId = 1L;

    // GUARDAR UN PAGO
    public Pago guardar(Pago pago) {
        pago.setId(siguienteId);
        siguienteId++;
        pagos.add(pago);
        return pago;
    }

    // BUSCAR UN PAGO POR ID
    public Pago buscarPorId(Long id) {
        for (Pago pago : pagos) {
            if (pago.getId().equals(id)) {
                return pago;
            }
        }
        return null;
    }

    // BUSCAR TODOS LOS PAGOS DE UNA DEUDA
    public List<Pago> buscarPorDeudaId(Long deudaId) {
        List<Pago> resultado = new ArrayList<>();

        for (Pago pago : pagos) {
            if (pago.getDeudaId().equals(deudaId)) {
                resultado.add(pago);
            }
        }

        return resultado;
    }

    // LISTAR TODOS LOS PAGOS
    public List<Pago> buscarTodas() {
        return pagos;
    }

    // ELIMINAR UN PAGO
    public boolean eliminar(Long id) {
        Pago pago = buscarPorId(id);

        if (pago != null) {
            pagos.remove(pago);
            return true;
        }

        return false;
    }

    // ELIMINAR TODOS LOS PAGOS DE UNA DEUDA
    public void eliminarPorDeudaId(Long deudaId) {
        pagos.removeIf(pago -> pago.getDeudaId().equals(deudaId));
    }

}
