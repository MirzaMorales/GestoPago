package com.proyecto.servicios.service.correo;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.io.UnsupportedEncodingException;
import java.time.ZoneId;

/** Envía el comprobante de compra con la misma configuración SMTP que los códigos de verificación. */
@Slf4j
@Component
public class CorreoCompraSender {

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String remitente;
    private final ZoneId zona;
    private final boolean sinEnvio;

    public CorreoCompraSender(ObjectProvider<JavaMailSender> mailSender,
                              @Value("${app.2fa.remitente:${spring.mail.username:}}") String remitente,
                              @Value("${gestopago.tx.zona-horaria:America/Mexico_City}") String zonaHoraria,
                              @Value("${app.2fa.log-codigo:false}") boolean sinEnvio) {
        this.mailSender = mailSender;
        this.remitente = remitente;
        this.zona = ZoneId.of(zonaHoraria);
        this.sinEnvio = sinEnvio;
    }

    /**
     * @throws IllegalStateException si no hay SMTP configurado o el mensaje no se puede armar
     * @throws org.springframework.mail.MailException si el servidor de correo rechaza el envío
     */
    public void enviar(ComprobanteCompra comprobante) {
        if (sinEnvio) { // desarrollo local sin SMTP
            log.warn("[CORREO-DEV] {}", PlantillaComprobante.asunto(comprobante));
            return;
        }
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            throw new IllegalStateException("El servidor de correo no está configurado");
        }
        MimeMessage mensaje = sender.createMimeMessage();
        try {
            MimeMessageHelper ayuda = new MimeMessageHelper(mensaje, true, "UTF-8");
            if (!remitente.isBlank()) {
                ayuda.setFrom(remitente, "Pagaki");
            }
            ayuda.setTo(comprobante.destinatario());
            ayuda.setSubject(PlantillaComprobante.asunto(comprobante));
            ayuda.setText(PlantillaComprobante.texto(comprobante, zona), PlantillaComprobante.html(comprobante, zona));
        } catch (MessagingException | UnsupportedEncodingException e) {
            throw new IllegalStateException("No se pudo preparar el correo de la compra", e);
        }
        sender.send(mensaje);
    }
}
