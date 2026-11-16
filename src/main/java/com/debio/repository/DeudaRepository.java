package com.debio.repository;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Repository;

import com.debio.model.Deuda;

@Repository
public class DeudaRepository {

    private List<Deuda> deudas = new ArrayList<>();
    private Long siguienteId = 1L;

    // GUARDAR UNA DEUDA

    public Deuda guardar(Deuda deuda) {
        deuda.setId(siguienteId);
        siguienteId++;

        deudas.add(deuda);

        return deuda;
    }

    // BUSCAR UNA DEUDA POR ID

    public Deuda buscarPorId(Long id) {
        for (Deuda deuda : deudas) {
            if (deuda.getId().equals(id)) {
                return deuda;
            }
        }

        return null;
    }

    // LISTAR TODAS LAS DEUDAS

    public List<Deuda> buscarTodas() {
        return deudas;
    }

    // ELIMINAR UNA DEUDA

    public boolean eliminar(Long id) {
        Deuda deuda = buscarPorId(id);

        if (deuda != null) {
            deudas.remove(deuda);
            return true;
        }

        return false;
    }

    public boolean tieneDeudas(Long personaId) {
        for (Deuda deuda : deudas) {
            if (deuda.getPersonaDeudoraId().equals(personaId)
                    || deuda.getPersonaAcreedoraId().equals(personaId)) {
                return true;
            }
        }

        return false;
    }
}
