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
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"usuario_id", "finalidad"}))
public class CodigoCorreo {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;
    @Column(nullable = false)
    private String finalidad;
    private String destino;
    private String hash;
    private Instant emitido;
    private Instant caducidad;
    private int intentos;
    @Version
    private Long version;

    public CodigoCorreo() {
    }

    public CodigoCorreo(Long usuarioId, String finalidad) {
        this.usuarioId = usuarioId;
        this.finalidad = finalidad;
    }

    public void renovar(String destino, String hash, Instant ahora) {
        this.destino = destino;
        this.hash = hash;
        this.emitido = ahora;
        this.caducidad = ahora.plusSeconds(600);
        this.intentos = 0;
    }

    public String getDestino() { return destino; }
    public String getHash() { return hash; }
    public Instant getEmitido() { return emitido; }
    public Instant getCaducidad() { return caducidad; }
    public int getIntentos() { return intentos; }
    public void sumarIntento() { intentos++; }
    public void consumir() { hash = null; }
}
