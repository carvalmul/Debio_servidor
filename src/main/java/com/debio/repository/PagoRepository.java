package com.debio.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.debio.model.Pago;

public interface PagoRepository extends JpaRepository<Pago, Long> {

    List<Pago> findByDeudaId(Long deudaId);

    void deleteByDeudaId(Long deudaId);
}
