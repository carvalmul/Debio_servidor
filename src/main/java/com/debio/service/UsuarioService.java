package com.debio.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.debio.dto.RegistroUsuarioDTO;
import com.debio.model.Persona;
import com.debio.model.Usuario;
import com.debio.repository.PersonaRepository;
import com.debio.repository.UsuarioRepository;

@Service
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final PersonaRepository personaRepository;
    private final PasswordEncoder passwordEncoder;

    public UsuarioService(
            UsuarioRepository usuarioRepository,
            PersonaRepository personaRepository,
            PasswordEncoder passwordEncoder) {

        this.usuarioRepository = usuarioRepository;
        this.personaRepository = personaRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public void registrarUsuario(RegistroUsuarioDTO datos) {

        String email = datos.getEmail()
                .trim()
                .toLowerCase(Locale.ROOT);

        if (usuarioRepository.existsByEmail(email)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ya existe un usuario con ese email"
            );
        }

        if (datos.getPassword()
                .getBytes(StandardCharsets.UTF_8).length > 72) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La contraseña supera la longitud permitida"
            );
        }

        String passwordProtegida =
                passwordEncoder.encode(datos.getPassword());

        Usuario usuario = new Usuario(
                datos.getNombre().trim(),
                email,
                passwordProtegida
        );

        Usuario usuarioGuardado =
                usuarioRepository.save(usuario);

        Persona personaPropia =
                new Persona(usuarioGuardado.getNombre());

        personaPropia.setUsuarioId(usuarioGuardado.getId());

        Persona personaGuardada =
                personaRepository.save(personaPropia);

        usuarioGuardado.setPersonaPropiaId(
                personaGuardada.getId()
        );

        usuarioRepository.save(usuarioGuardado);
    }

    public Usuario obtenerUsuarioActual() {

        Authentication authentication =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Debes iniciar sesión"
            );
        }

        String email = authentication.getName();

        return usuarioRepository.findByEmail(email)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Usuario no encontrado"
                        ));
    }

    public Long obtenerUsuarioActualId() {

        return obtenerUsuarioActual().getId();
    }
}