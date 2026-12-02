package com.debio.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

@Entity
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String nombre;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false, length = 100)
    private String password;

    private Long personaPropiaId;

    @Column(length = 36)
    private String versionSesion;

    public Usuario() {
    }

    public Usuario(String nombre, String email, String password) {
        this.nombre = nombre;
        this.email = email;
        this.password = password;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public Long getPersonaPropiaId() {
        return personaPropiaId;
    }

    public void setPersonaPropiaId(Long personaPropiaId) {
        this.personaPropiaId = personaPropiaId;
    }
    public String getVersionSesion() {
        return versionSesion;
    }

    public void setVersionSesion(String versionSesion) {
        this.versionSesion = versionSesion;
    }

    public String claveSesion() {
        return "SESSION_" + id + "_" +
                (versionSesion == null ? "inicial" : versionSesion);
    }

    private Boolean emailVerificado;
    public boolean isEmailVerificado() {
        return Boolean.TRUE.equals(emailVerificado);
    }

    public void setEmailVerificado(boolean emailVerificado) {
        this.emailVerificado = emailVerificado;
    }
}
