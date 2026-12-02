package com.debio.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.HtmlUtils;

@Service
public class CorreoService {
    private final JavaMailSender mailSender;
    private final String remitente;
    private final String frontend;

    public CorreoService(JavaMailSender mailSender,
            @Value("${debio.mail.from}") String remitente,
            @Value("${debio.frontend.url}") String frontend) {
        this.mailSender = mailSender;
        this.remitente = remitente;
        this.frontend = frontend;
    }

    public void enviarCodigo(String email, String finalidad, String codigo) {
        String texto = "Tu código para " + finalidad + " es " + codigo
                + ". Caduca en 10 minutos. Si no lo has solicitado, ignora este mensaje.";
        String contenido = "<h2>Tu código de seguridad</h2><p>Introduce este código para "
                + HtmlUtils.htmlEscape(finalidad) + ":</p>"
                + "<p style=\"font-size:32px;font-weight:bold;letter-spacing:6px;\">"
                + HtmlUtils.htmlEscape(codigo) + "</p>"
                + "<p>Caduca en 10 minutos. Si no lo has solicitado, ignora este mensaje. No compartas el código.</p>";
        enviar(email, "Debio · Código de seguridad", texto, contenido);
    }

    public void enviarAmistad(String email, String nombre) {
        String texto = nombre + " quiere agregarte a Debio. Inicia sesión para aceptar o rechazar la solicitud: " + frontend;
        String contenido = "<h2>Nueva solicitud de amistad</h2><p>" + HtmlUtils.htmlEscape(nombre)
                + " quiere agregarte a Debio. Accede a Notificaciones para aceptar o rechazar.</p>" + enlace();
        enviar(email, "Debio · Solicitud de amistad", texto, contenido);
    }

    public void enviarDeuda(String email, String nombre) {
        String texto = nombre + " te ha enviado una propuesta de deuda. Accede a Debio para revisarla: " + frontend;
        String contenido = "<h2>Nueva propuesta de deuda</h2><p>" + HtmlUtils.htmlEscape(nombre)
                + " te ha enviado una propuesta. No afectará a tu saldo hasta que la aceptes.</p>" + enlace();
        enviar(email, "Debio · Propuesta de deuda", texto, contenido);
    }

    public void enviarCambioDeuda(String email, String nombre) {
        String texto = nombre + " te solicita modificar o eliminar una deuda compartida. Revisa Notificaciones: " + frontend;
        String contenido = "<h2>Solicitud de cambio de deuda</h2><p>" + HtmlUtils.htmlEscape(nombre)
                + " ha solicitado un cambio. La deuda actual no cambia hasta que lo confirmes.</p>" + enlace();
        enviar(email, "Debio · Solicitud de cambio", texto, contenido);
    }

    public void enviarSolicitudPago(String email, String nombre) {
        String texto = nombre + " ha registrado un pago pendiente de tu confirmación. Revisa Notificaciones: " + frontend;
        String contenido = "<h2>Confirma un pago</h2><p>" + HtmlUtils.htmlEscape(nombre)
                + " ha indicado que ha realizado un pago. Confírmalo solo si has recibido el dinero.</p>" + enlace();
        enviar(email, "Debio · Confirmación de pago", texto, contenido);
    }

    public void enviarAvisoCuenta(String email, String cambio) {
        String texto = "Se ha " + cambio + " en tu cuenta de Debio. Si no reconoces este cambio, protege tu cuenta y recupera tu contraseña desde Debio: " + frontend;
        String contenido = "<h2>Aviso de seguridad</h2><p>Se ha " + HtmlUtils.htmlEscape(cambio)
                + " en tu cuenta de Debio.</p><p>Si no reconoces este cambio, protege tu cuenta y recupera tu contraseña desde Debio.</p>" + enlace();
        enviar(email, "Debio · Aviso de seguridad", texto, contenido);
    }

    private String enlace() {
        return "<p><a style=\"display:inline-block;background:#91e68f;color:#102619;padding:12px 22px;"
                + "border-radius:12px;text-decoration:none;font-weight:bold;\" href=\""
                + HtmlUtils.htmlEscape(frontend) + "\">Abrir Debio</a></p>";
    }

    private void enviar(String email, String asunto, String texto, String contenido) {
        String html = "<html lang=\"es\"><body style=\"background:#f4f7f4;color:#14251c;font-family:Arial,sans-serif;padding:24px;\">"
                + "<div style=\"max-width:520px;margin:0 auto;background:white;border-radius:18px;padding:30px;line-height:1.6;\">"
                + "<img src=\"cid:debio-logo\" alt=\"Debio\" width=\"170\" style=\"display:block;border:0;max-width:100%;height:auto;\">" + contenido
                + "<p style=\"color:#52675a;font-size:12px;\">Debio · Tus cuentas claras</p></div></body></html>";
        try {
            MimeMessage mensaje = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mensaje, true, "UTF-8");
            helper.setFrom(remitente);
            helper.setTo(email);
            helper.setSubject(asunto);
            helper.setText(texto, html);
            helper.addInline("debio-logo", new ClassPathResource("mail/debio-logo.png"), "image/png");
            mailSender.send(mensaje);
        } catch (MailException | MessagingException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No se ha podido enviar el correo. Inténtalo más tarde");
        }
    }
}
