package com.debio.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.debio.model.Persona;

public interface PersonaRepository extends JpaRepository<Persona, Long> {

}