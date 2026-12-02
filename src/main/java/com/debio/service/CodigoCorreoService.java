package com.debio.service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import com.debio.model.CodigoCorreo;
import com.debio.repository.CodigoCorreoRepository;

@Service
public class CodigoCorreoService {
    private final CodigoCorreoRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final CorreoService correoService;
    private final SecureRandom random = new SecureRandom();

    public CodigoCorreoService(CodigoCorreoRepository repository,
            PasswordEncoder passwordEncoder, CorreoService correoService) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.correoService = correoService;
    }

    // Se invoca dentro de una transacción del servicio de usuarios.
    public void emitir(Long usuarioId, String finalidad, String destino) {
        Instant ahora = Instant.now();
        CodigoCorreo registro = repository.findByUsuarioIdAndFinalidad(usuarioId, finalidad)
                .orElseGet(() -> new CodigoCorreo(usuarioId, finalidad));
        if (registro.getEmitido() != null && ahora.isBefore(registro.getEmitido().plusSeconds(60))) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Espera un minuto antes de solicitar otro código");
        }
        String codigo = String.format(Locale.ROOT, "%06d", random.nextInt(1000000));
        registro.renovar(destino, passwordEncoder.encode(codigo), ahora);
        repository.saveAndFlush(registro);
        correoService.enviarCodigo(destino, finalidad, codigo);
    }

    // El llamante conserva el intento fallido mediante noRollbackFor.
    public boolean consumir(Long usuarioId, String finalidad, String destino, String codigo) {
        CodigoCorreo registro = repository.findByUsuarioIdAndFinalidad(usuarioId, finalidad).orElse(null);
        if (registro == null || registro.getHash() == null || registro.getIntentos() >= 5
                || !Instant.now().isBefore(registro.getCaducidad())
                || !destino.equals(registro.getDestino())) {
            return false;
        }
        registro.sumarIntento();
        boolean correcto = passwordEncoder.matches(codigo, registro.getHash());
        if (correcto) {
            registro.consumir();
        }
        repository.saveAndFlush(registro);
        return correcto;
    }

    public void invalidar(Long usuarioId, String finalidad) {
        repository.findByUsuarioIdAndFinalidad(usuarioId, finalidad).ifPresent(registro -> {
            registro.consumir();
            repository.save(registro);
        });
    }
}
