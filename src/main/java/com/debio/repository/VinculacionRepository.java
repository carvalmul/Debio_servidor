package com.debio.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.debio.model.Vinculacion;

public interface VinculacionRepository extends JpaRepository<Vinculacion, Long> {

    List<Vinculacion> findAllByPropietarioIdOrUsuarioVinculadoId(Long propietarioId, Long usuarioVinculadoId);

    Optional<Vinculacion> findByPropietarioIdAndPersonaId(Long propietarioId, Long personaId);

    Optional<Vinculacion> findByCodigoHash(String codigoHash);

    void deleteByPropietarioIdAndPersonaId(Long propietarioId, Long personaId);
}
