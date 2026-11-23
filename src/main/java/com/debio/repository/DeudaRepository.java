package com.debio.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.debio.model.Deuda;

public interface DeudaRepository extends JpaRepository<Deuda, Long> {

    boolean existsByPersonaDeudoraIdOrPersonaAcreedoraId(
        Long personaDeudoraId,
        Long personaAcreedoraId
    );
}
