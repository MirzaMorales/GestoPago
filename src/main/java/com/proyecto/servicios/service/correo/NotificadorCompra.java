package com.proyecto.servicios.service.correo;

import com.proyecto.servicios.service.CompraActualizadaEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Avisa por correo el estado de cada compra registrada. Se ejecuta aparte y solo cuando el cambio ya se guardó:
 * un correo lento o caído nunca retrasa ni deshace un pago.
 */
@Slf4j
@Component
public class NotificadorCompra {

    private final ComprobanteService comprobantes;
    private final CorreoCompraSender correo;

    public NotificadorCompra(ComprobanteService comprobantes, CorreoCompraSender correo) {
        this.comprobantes = comprobantes;
        this.correo = correo;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alActualizarse(CompraActualizadaEvent evento) {
        try {
            comprobantes.de(evento.transaccionId()).ifPresent(correo::enviar);
        } catch (RuntimeException e) {
            // Solo la clase del error: el mensaje del servidor de correo puede incluir la dirección del cliente.
            log.error("No se pudo enviar el correo de la compra {}: {}", evento.transaccionId(), e.getClass().getSimpleName());
        }
    }
}
