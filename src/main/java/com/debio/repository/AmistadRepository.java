package com.debio.repository;

import java.util.List;
import java.time.Instant;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import com.debio.model.Amistad;

public interface AmistadRepository extends JpaRepository<Amistad, Long> {
    Optional<Amistad> findByUsuarioAIdAndUsuarioBId(Long a, Long b);
    List<Amistad> findAllByUsuarioAIdOrUsuarioBId(Long a, Long b);
    Optional<Amistad> findByPersonaAIdOrPersonaBId(Long a, Long b);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Amistad> findOneById(Long id);


    long countBySolicitanteIdAndSolicitadaAfter(Long solicitanteId, Instant desde);
}
