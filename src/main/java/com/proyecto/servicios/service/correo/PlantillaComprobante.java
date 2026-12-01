package com.proyecto.servicios.service.correo;

import com.proyecto.servicios.model.EstadoCompra;
import org.springframework.web.util.HtmlUtils;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Diseño del correo de compra. Se arma con tablas y estilos en línea, que es lo que respetan los lectores de
 * correo, y todo dato se escapa antes de insertarlo en el HTML.
 */
public final class PlantillaComprobante {

    private static final Locale MEXICO = Locale.forLanguageTag("es-MX");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy, HH:mm", MEXICO);

    private record Estilo(String titulo, String explicacion, String color, String fondo, String simbolo) {
    }

    private PlantillaComprobante() {
    }

    private static Estilo estilo(EstadoCompra estado) {
        return switch (estado) {
            case EXITOSA -> new Estilo("Compra exitosa", "GestoPago confirmó la operación.",
                    "#157347", "#e8f5ee", "&#10003;");
            case RECHAZADA -> new Estilo("Compra rechazada",
                    "La operación no se realizó y no se hizo ningún cargo a tu cuenta.", "#b42318", "#fdecea", "&#10005;");
            default -> new Estilo("Compra pendiente",
                    "GestoPago aún no confirma el resultado. El importe queda retenido hasta confirmarlo.",
                    "#9a6700", "#fff4d6", "&#8987;");
        };
    }

    public static String asunto(ComprobanteCompra c) {
        return "Pagaki: " + estilo(c.estado()).titulo().toLowerCase(MEXICO) + " (folio " + c.folio() + ")";
    }

    private static String dinero(BigDecimal importe) {
        return NumberFormat.getCurrencyInstance(Locale.US).format(importe);
    }

    private static Map<String, String> datos(ComprobanteCompra c, ZoneId zona) {
        Map<String, String> filas = new LinkedHashMap<>();
        filas.put("Producto", c.producto());
        filas.put("Referencia", c.referencia());
        filas.put("Cuenta", c.cuenta());
        filas.put("Fecha y hora", c.fecha() == null ? null : FECHA.format(c.fecha().atZoneSameInstant(zona)));
        filas.put("Folio", String.valueOf(c.folio()));
        filas.put("UPC", c.upc());
        if (c.estado() == EstadoCompra.EXITOSA) {
            filas.put("Autorización", c.numAutorizacion());
            filas.put("ID GestoPago", c.idTxGestoPago());
            if (c.comision() != null && c.comision().signum() > 0) {
                filas.put("Comisión", dinero(c.comision()));
            }
        }
        filas.put("Cargo a tu cuenta", switch (c.estado()) {
            case EXITOSA -> dinero(c.monto());
            case RECHAZADA -> "Ninguno: tu saldo no cambió";
            default -> "Retenido hasta confirmar";
        });
        filas.values().removeIf(v -> v == null || v.isBlank());
        return filas;
    }

    /** Versión sin formato, para lectores que no muestran HTML. */
    public static String texto(ComprobanteCompra c, ZoneId zona) {
        Estilo e = estilo(c.estado());
        StringBuilder s = new StringBuilder("Pagaki\n\nHola, ").append(c.nombre()).append(".\n\n")
                .append(e.titulo()).append(" por ").append(dinero(c.monto())).append("\n")
                .append(c.motivo() != null ? c.motivo() : e.explicacion()).append("\n\n");
        datos(c, zona).forEach((k, v) -> s.append(k).append(": ").append(v).append("\n"));
        if (c.sugerencia() != null) {
            s.append("\n¿Qué puedo hacer? ").append(c.sugerencia()).append("\n");
        }
        if (c.leyenda() != null) {
            s.append("\n").append(c.leyenda()).append("\n");
        }
        return s.append("\nEste correo se envía automáticamente; no lo respondas.\n").toString();
    }

    public static String html(ComprobanteCompra c, ZoneId zona) {
        Estilo e = estilo(c.estado());
        StringBuilder filas = new StringBuilder();
        datos(c, zona).forEach((k, v) -> filas
                .append("<tr><td style=\"padding:10px 0;border-bottom:1px solid #e6ecea;color:#5b6b68;font-size:14px;\">")
                .append(esc(k))
                .append("</td><td align=\"right\" style=\"padding:10px 0;border-bottom:1px solid #e6ecea;color:#17302e;")
                .append("font-size:14px;font-weight:bold;word-break:break-word;\">")
                .append(esc(v)).append("</td></tr>"));

        String sugerencia = c.sugerencia() == null ? "" : bloque(e.fondo(),
                "<strong>¿Qué puedo hacer?</strong><br>" + esc(c.sugerencia()));
        String leyenda = c.leyenda() == null ? "" : bloque("#f3f6f5", esc(c.leyenda()));

        return """
                <!DOCTYPE html>
                <html lang="es"><head><meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1"></head>
                <body style="margin:0;padding:0;background:#eef3f2;font-family:Arial,Helvetica,sans-serif;">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="background:#eef3f2;padding:24px 12px;">
                <tr><td align="center">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:560px;background:#ffffff;border-radius:16px;overflow:hidden;">
                <tr><td style="background:#0f766e;padding:20px 28px;color:#ffffff;font-size:22px;font-weight:bold;">Pagaki<span style="font-size:13px;font-weight:normal;opacity:.85;"> &nbsp;con GestoPago</span></td></tr>
                <tr><td align="center" style="background:%s;padding:28px;">
                <div style="display:inline-block;width:56px;height:56px;line-height:56px;border-radius:28px;background:%s;color:#ffffff;font-size:28px;">%s</div>
                <div style="margin-top:12px;color:%s;font-size:22px;font-weight:bold;">%s</div>
                <div style="margin-top:6px;color:#17302e;font-size:34px;font-weight:bold;">%s</div>
                <div style="margin-top:8px;color:#3f524f;font-size:14px;line-height:1.5;">%s</div>
                </td></tr>
                <tr><td style="padding:24px 28px 8px;">
                <div style="color:#17302e;font-size:15px;margin-bottom:8px;">Hola, %s. Este es el resumen de tu compra:</div>
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0">%s</table>
                %s%s
                </td></tr>
                <tr><td style="padding:16px 28px 24px;color:#7a8a87;font-size:12px;line-height:1.5;">Este correo se envía automáticamente; no lo respondas. Si no reconoces esta compra, cambia tu contraseña y tu PIN.</td></tr>
                </table>
                </td></tr></table>
                </body></html>
                """.formatted(e.fondo(), e.color(), e.simbolo(), e.color(), e.titulo(), esc(dinero(c.monto())),
                esc(c.motivo() != null ? c.motivo() : e.explicacion()), esc(c.nombre()), filas, sugerencia, leyenda);
    }

    private static String bloque(String fondo, String contenido) {
        return "<div style=\"margin-top:16px;padding:14px 16px;border-radius:10px;background:" + fondo
                + ";color:#17302e;font-size:13px;line-height:1.5;\">" + contenido + "</div>";
    }

    private static String esc(String valor) {
        return HtmlUtils.htmlEscape(valor == null ? "" : valor, "UTF-8");
    }
}
