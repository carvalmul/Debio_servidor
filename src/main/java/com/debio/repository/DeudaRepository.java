package com.debio.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.debio.model.Deuda;

public interface DeudaRepository
        extends JpaRepository<Deuda, Long> {

    List<Deuda> findAllByUsuarioId(Long usuarioId);

    Optional<Deuda> findByIdAndUsuarioId(
            Long id, Long usuarioId);

    boolean existsByPersonaDeudoraIdOrPersonaAcreedoraId(
            Long personaDeudoraId,
            Long personaAcreedoraId);


    List<Deuda> findAllByAmistadId(Long amistadId);
    List<Deuda> findAllByUsuarioDeudorIdOrUsuarioAcreedorId(Long deudor, Long acreedor);
}
