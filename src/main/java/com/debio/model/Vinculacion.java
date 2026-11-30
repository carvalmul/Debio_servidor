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
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"propietario_id", "persona_id"}))
public class Vinculacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "propietario_id", nullable = false)
    private Long propietarioId;

    @Column(name = "persona_id", nullable = false)
    private Long personaId;

    private Long usuarioVinculadoId;

    @Column(unique = true, length = 64)
    private String codigoHash;

    @Column(nullable = false)
    private Instant caducidad;

    // Evita que dos cuentas acepten simultáneamente la misma invitación.
    @Version
    private Long version;

    public Vinculacion() {
    }

    public Vinculacion(Long propietarioId, Long personaId, String codigoHash, Instant caducidad) {
        this.propietarioId = propietarioId;
        this.personaId = personaId;
        this.codigoHash = codigoHash;
        this.caducidad = caducidad;
    }

    public Long getId() {
        return id;
    }

    public Long getPropietarioId() {
        return propietarioId;
    }

    public Long getPersonaId() {
        return personaId;
    }

    public Long getUsuarioVinculadoId() {
        return usuarioVinculadoId;
    }

    public void setUsuarioVinculadoId(Long usuarioVinculadoId) {
        this.usuarioVinculadoId = usuarioVinculadoId;
    }

    public String getCodigoHash() {
        return codigoHash;
    }

    public void setCodigoHash(String codigoHash) {
        this.codigoHash = codigoHash;
    }

    public Instant getCaducidad() {
        return caducidad;
    }
}
