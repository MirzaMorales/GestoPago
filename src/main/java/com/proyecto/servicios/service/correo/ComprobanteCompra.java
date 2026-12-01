package com.proyecto.servicios.service.correo;

import com.proyecto.servicios.model.EstadoCompra;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Datos del comprobante que se envía por correo. No incluye PIN, número de cuenta completo ni texto del proveedor. */
public record ComprobanteCompra(
        String destinatario,
        String nombre,
        EstadoCompra estado,
        Long folio,
        String upc,
        String producto,
        String referencia,
        BigDecimal monto,
        BigDecimal comision,
        String cuenta,
        OffsetDateTime fecha,
        String idTxGestoPago,
        String numAutorizacion,
        String motivo,
        String sugerencia,
        String leyenda
) {
}
