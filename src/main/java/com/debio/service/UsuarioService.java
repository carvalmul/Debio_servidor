package com.debio.service;

import java.nio.charset.StandardCharsets;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import org.springframework.dao.DataIntegrityViolationException;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.debio.dto.RegistroUsuarioDTO;
import com.debio.dto.RestablecerPasswordDTO;
import com.debio.dto.EditarPerfilDTO;
import com.debio.dto.CambiarPasswordDTO;
import com.debio.model.Persona;
import com.debio.model.Usuario;
import com.debio.repository.PersonaRepository;
import com.debio.repository.UsuarioRepository;

@Service
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final PersonaRepository personaRepository;
    private final PasswordEncoder passwordEncoder;
    private final CodigoCorreoService codigos;
    private final EntityManager entityManager;
    private final CorreoService correoService;
    private static final Logger LOGGER = LoggerFactory.getLogger(UsuarioService.class);

    public UsuarioService(
            UsuarioRepository usuarioRepository,
            PersonaRepository personaRepository,
            PasswordEncoder passwordEncoder, CodigoCorreoService codigos, EntityManager entityManager, CorreoService correoService) {

        this.usuarioRepository = usuarioRepository;
        this.personaRepository = personaRepository;
        this.passwordEncoder = passwordEncoder;
        this.codigos = codigos;
        this.entityManager = entityManager;
        this.correoService = correoService;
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

        usuarioGuardado.setEmailVerificado(false);
        usuarioRepository.save(usuarioGuardado);
        codigos.emitir(usuarioGuardado.getId(), "verificar tu cuenta", email);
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

        Usuario usuario = usuarioRepository.findByEmail(email)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Usuario no encontrado"
                        ));

        boolean sesionValida = authentication.getAuthorities().stream()
                .anyMatch(autoridad -> autoridad.getAuthority().equals(usuario.claveSesion()));

        if (!sesionValida || !usuario.isEmailVerificado()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "La sesión ha caducado. Vuelve a iniciar sesión");
        }

        return usuario;
    }

    public Long obtenerUsuarioActualId() {

        return obtenerUsuarioActual().getId();
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public void editarPerfil(EditarPerfilDTO datos) {

        Usuario usuario = bloquearUsuarioActual();
        comprobarPassword(usuario, datos.getPasswordActual());

        String nombre = datos.getNombre().trim();
        String email = datos.getEmail().trim().toLowerCase(Locale.ROOT);

        if (!email.equals(usuario.getEmail()) && usuarioRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Correo no disponible");
        }

        Persona persona = personaRepository
                .findByIdAndUsuarioId(usuario.getPersonaPropiaId(), usuario.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "No se ha encontrado tu persona propia"));

        if (!email.equals(usuario.getEmail())) {
            if (datos.getCodigo() == null || !codigos.consumir(usuario.getId(), "cambiar tu correo", email, datos.getCodigo())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Código de verificación incorrecto o caducado");
            }
        }
        String correoAnterior = usuario.getEmail();
        boolean nombreCambiado = !usuario.getNombre().equals(nombre);
        boolean correoCambiado = !correoAnterior.equals(email);
        usuario.setNombre(nombre);
        usuario.setEmail(email);
        codigos.invalidar(usuario.getId(), "cambiar tu correo");
        codigos.invalidar(usuario.getId(), "recuperar tu contraseña");
        usuario.setVersionSesion(UUID.randomUUID().toString());
        persona.setNombre(nombre);
        personaRepository.save(persona);

        try {
            usuarioRepository.saveAndFlush(usuario);
            if (nombreCambiado || correoCambiado) {
                String cambio = correoCambiado && nombreCambiado ? "modificado el nombre y el correo electrónico"
                        : correoCambiado ? "modificado el correo electrónico" : "modificado el nombre de usuario";
                avisarCambio(correoAnterior, cambio);
                if (correoCambiado) avisarCambio(email, cambio);
            }
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Correo no disponible");
        }
    }

    @Transactional
    public void cambiarPassword(CambiarPasswordDTO datos) {

        Usuario usuario = bloquearUsuarioActual();
        comprobarPassword(usuario, datos.getPasswordActual());

        if (datos.getPasswordNueva().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La contraseña supera la longitud permitida");
        }

        usuario.setPassword(passwordEncoder.encode(datos.getPasswordNueva()));
        codigos.invalidar(usuario.getId(), "recuperar tu contraseña");
        codigos.invalidar(usuario.getId(), "cambiar tu correo");
        usuario.setVersionSesion(UUID.randomUUID().toString());
        usuarioRepository.save(usuario);
        avisarCambio(usuario.getEmail(), "cambiado la contraseña");
    }

    private void avisarCambio(String email, String cambio) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    correoService.enviarAvisoCuenta(email, cambio);
                } catch (RuntimeException e) {
                    LOGGER.warn("No se pudo enviar un aviso de seguridad de cuenta");
                }
            }
        });
    }

    private void comprobarPassword(Usuario usuario, String password) {

        if (password.getBytes(StandardCharsets.UTF_8).length > 72
                || !passwordEncoder.matches(password, usuario.getPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Contraseña actual incorrecta");
        }
    }


    @Transactional
    public void reenviarVerificacion(String email) {
        Usuario usuario = buscarPorCorreoBloqueado(email);
        if (usuario != null && !usuario.isEmailVerificado()) {
            emitirSiDisponible(usuario, "verificar tu cuenta");
        }
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public void verificarCorreo(String email, String codigo) {
        Usuario usuario = buscarPorCorreoBloqueado(email);
        if (usuario == null || usuario.isEmailVerificado()
                || !codigos.consumir(usuario.getId(), "verificar tu cuenta", usuario.getEmail(), codigo)) {
            throw codigoIncorrecto();
        }
        usuario.setEmailVerificado(true);
        usuarioRepository.save(usuario);
    }

    @Transactional
    public void solicitarRecuperacion(String email) {
        Usuario usuario = buscarPorCorreoBloqueado(email);
        if (usuario != null && usuario.isEmailVerificado()) {
            emitirSiDisponible(usuario, "recuperar tu contraseña");
        }
    }

    private void emitirSiDisponible(Usuario usuario, String finalidad) {
        try {
            codigos.emitir(usuario.getId(), finalidad, usuario.getEmail());
        } catch (ResponseStatusException e) {
            if (e.getStatusCode() != HttpStatus.TOO_MANY_REQUESTS) {
                throw e;
            }
        }
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public void restablecerPassword(RestablecerPasswordDTO datos) {
        if (datos.getPasswordNueva().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Contraseña demasiado larga");
        }
        Usuario usuario = buscarPorCorreoBloqueado(datos.getEmail());
        if (usuario == null || !usuario.isEmailVerificado()
                || !codigos.consumir(usuario.getId(), "recuperar tu contraseña", usuario.getEmail(), datos.getCodigo())) {
            throw codigoIncorrecto();
        }
        usuario.setPassword(passwordEncoder.encode(datos.getPasswordNueva()));
        usuario.setVersionSesion(UUID.randomUUID().toString());
        codigos.invalidar(usuario.getId(), "cambiar tu correo");
        usuarioRepository.save(usuario);
        avisarCambio(usuario.getEmail(), "restablecido la contraseña");
    }

    @Transactional
    public void solicitarCambioCorreo(EditarPerfilDTO datos) {
        Usuario usuario = bloquearUsuarioActual();
        comprobarPassword(usuario, datos.getPasswordActual());
        String email = normalizar(datos.getEmail());
        if (usuario.getEmail().equals(email) || usuarioRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Correo no disponible");
        }
        codigos.emitir(usuario.getId(), "cambiar tu correo", email);
    }

    private String normalizar(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private ResponseStatusException codigoIncorrecto() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Código incorrecto o caducado");
    }


    public Usuario bloquearUsuarioActual() {
        Usuario usuario = obtenerUsuarioActual();
        Usuario bloqueado = usuarioRepository.findOneById(usuario.getId()).orElseThrow(this::codigoIncorrecto);
        entityManager.refresh(bloqueado, LockModeType.PESSIMISTIC_WRITE);
        // Comprueba de nuevo las credenciales de sesión tras adquirir el bloqueo.
        return obtenerUsuarioActual();
    }

    private Usuario buscarPorCorreoBloqueado(String email) {
        String normalizado = normalizar(email);
        Usuario usuario = usuarioRepository.findByEmail(normalizado).orElse(null);
        if (usuario == null) return null;
        entityManager.refresh(usuario, LockModeType.PESSIMISTIC_WRITE);
        return normalizado.equals(usuario.getEmail()) ? usuario : null;
    }
}
