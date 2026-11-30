package com.debio.model;

import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"usuario_a_id", "usuario_b_id"}))
public class Amistad {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "usuario_a_id", nullable = false)
    private Long usuarioAId;
    @Column(name = "usuario_b_id", nullable = false)
    private Long usuarioBId;
    private Long solicitanteId;
    private Long personaAId;
    private Long personaBId;
    private String estado;
    private Instant solicitada;
    @Version
    private Long version;

    public Amistad() {
    }

    public Amistad(Long usuarioAId, Long usuarioBId, Long solicitanteId) {
        this.usuarioAId = usuarioAId;
        this.usuarioBId = usuarioBId;
        solicitar(solicitanteId);
    }

    public void solicitar(Long solicitanteId) {
        this.solicitanteId = solicitanteId;
        this.estado = "PENDIENTE";
        this.solicitada = Instant.now();
    }

    public Long getId() { return id; }
    public Long getUsuarioAId() { return usuarioAId; }
    public Long getUsuarioBId() { return usuarioBId; }
    public Long getSolicitanteId() { return solicitanteId; }
    public Long getPersonaAId() { return personaAId; }
    public void setPersonaAId(Long id) { personaAId = id; }
    public Long getPersonaBId() { return personaBId; }
    public void setPersonaBId(Long id) { personaBId = id; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public Instant getSolicitada() { return solicitada; }

    public boolean incluye(Long usuarioId) {
        return usuarioAId.equals(usuarioId) || usuarioBId.equals(usuarioId);
    }

    public Long otroUsuario(Long usuarioId) {
        if (usuarioAId.equals(usuarioId)) return usuarioBId;
        if (usuarioBId.equals(usuarioId)) return usuarioAId;
        throw new IllegalArgumentException("Usuario ajeno a la amistad");
    }

    public Long personaDelOtro(Long usuarioId) {
        if (usuarioAId.equals(usuarioId)) return personaAId;
        if (usuarioBId.equals(usuarioId)) return personaBId;
        throw new IllegalArgumentException("Usuario ajeno a la amistad");
    }
}
