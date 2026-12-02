package com.debio.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.debio.model.CodigoCorreo;

public interface CodigoCorreoRepository extends JpaRepository<CodigoCorreo, Long> {
    Optional<CodigoCorreo> findByUsuarioIdAndFinalidad(Long usuarioId, String finalidad);
}
