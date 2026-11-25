package com.debio.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.debio.model.Persona;

public interface PersonaRepository
        extends JpaRepository<Persona, Long> {

    List<Persona> findAllByUsuarioId(Long usuarioId);

    Optional<Persona> findByIdAndUsuarioId(
            Long id, Long usuarioId);
}