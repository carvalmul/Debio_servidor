package com.debio.controller;

import java.util.Map;
import java.util.HashMap;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.debio.dto.RegistroUsuarioDTO;
import com.debio.dto.CorreoDTO;
import com.debio.dto.VerificarCorreoDTO;
import com.debio.dto.RestablecerPasswordDTO;
import com.debio.model.Usuario;
import com.debio.service.UsuarioService;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final UsuarioService usuarioService;

    public AuthController(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    @PostMapping("/registro")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> registrarUsuario(
            @Valid @RequestBody RegistroUsuarioDTO datos) {

        usuarioService.registrarUsuario(datos);

        return Map.of(
                "mensaje", "Cuenta creada. Verifica tu correo"
        );
    }

    @GetMapping("/me")
    public Map<String, Object> obtenerUsuarioActual() {

        Usuario usuario =
                usuarioService.obtenerUsuarioActual();

        Map<String, Object> respuesta = new HashMap<>();

        respuesta.put("id", usuario.getId());
        respuesta.put("nombre", usuario.getNombre());
        respuesta.put("email", usuario.getEmail());
        respuesta.put("personaPropiaId",
                usuario.getPersonaPropiaId());

        return respuesta;
    }

    @GetMapping("/csrf")
    public Map<String, String> obtenerCsrf(CsrfToken csrfToken) {

        return Map.of(
                "token", csrfToken.getToken(),
                "headerName", csrfToken.getHeaderName()
        );
    }


    @PostMapping("/verificar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verificar(@Valid @RequestBody VerificarCorreoDTO datos) {
        usuarioService.verificarCorreo(datos.getEmail(), datos.getCodigo());
    }

    @PostMapping("/reenviar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reenviar(@Valid @RequestBody CorreoDTO datos) {
        usuarioService.reenviarVerificacion(datos.getEmail());
    }

    @PostMapping("/recuperar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void recuperar(@Valid @RequestBody CorreoDTO datos) {
        usuarioService.solicitarRecuperacion(datos.getEmail());
    }

    @PostMapping("/restablecer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void restablecer(@Valid @RequestBody RestablecerPasswordDTO datos) {
        usuarioService.restablecerPassword(datos);
    }
}
