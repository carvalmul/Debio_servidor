package com.debio.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.debio.dto.EditarPerfilDTO;
import com.debio.dto.CambiarPasswordDTO;
import com.debio.service.UsuarioService;

@RestController
@RequestMapping("/cuenta")
public class CuentaController {

    private final UsuarioService usuarioService;

    public CuentaController(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    @PutMapping("/perfil")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void editarPerfil(@Valid @RequestBody EditarPerfilDTO datos,
            HttpServletRequest request, HttpServletResponse response) {

        usuarioService.editarPerfil(datos);
        cerrarSesion(request, response);
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cambiarPassword(@Valid @RequestBody CambiarPasswordDTO datos,
            HttpServletRequest request, HttpServletResponse response) {

        usuarioService.cambiarPassword(datos);
        cerrarSesion(request, response);
    }

    private void cerrarSesion(HttpServletRequest request, HttpServletResponse response) {
        SecurityContextLogoutHandler logout = new SecurityContextLogoutHandler();
        logout.logout(request, response,
                SecurityContextHolder.getContext().getAuthentication());
    }


    @PostMapping("/correo/codigo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void solicitarCambioCorreo(@Valid @RequestBody EditarPerfilDTO datos) {
        usuarioService.solicitarCambioCorreo(datos);
    }
}
