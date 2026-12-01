package com.proyecto.servicios.service.correo;

import com.proyecto.servicios.model.EstadoCompra;
import com.proyecto.servicios.service.TextoComprobante;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

class PlantillaComprobanteTest {

    private static final ZoneId MEXICO = ZoneId.of("America/Mexico_City");

    private static ComprobanteCompra compra(EstadoCompra estado, String motivo, String sugerencia) {
        boolean ok = estado == EstadoCompra.EXITOSA;
        return new ComprobanteCompra("ana@example.com", "Ana", estado, 5L, "26113019420001",
                "Pago de Recibo Telcel", "5512345678", new BigDecimal("100.00"), ok ? new BigDecimal("3.00") : null,
                "************9604", OffsetDateTime.parse("2026-11-30T19:42:00-06:00"),
                ok ? "291620941" : null, ok ? "100074211" : null, motivo, sugerencia,
                "Para dudas o aclaraciones sobre tu pago llama a atención a clientes de tu proveedor.");
    }

    @Test
    void muestraEstadoImporteUpcYLeyendaEnLosTresEstados() throws IOException {
        var casos = java.util.Map.of(
                "exitosa", compra(EstadoCompra.EXITOSA, null, null),
                "rechazada", compra(EstadoCompra.RECHAZADA, "GestoPago rechazó la compra (código 55). No se hizo ningún cargo",
                        "GestoPago no autorizó al comercio para esta operación."),
                "pendiente", compra(EstadoCompra.PENDIENTE, "GestoPago aún no confirma el resultado", "No vuelvas a pagar."));
        Path carpeta = Files.createDirectories(Path.of("build", "correo"));
        for (var caso : casos.entrySet()) {
            String html = PlantillaComprobante.html(caso.getValue(), MEXICO);
            Files.writeString(carpeta.resolve(caso.getKey() + ".html"), html, StandardCharsets.UTF_8);

            assertTrue(html.contains("Compra " + caso.getKey()));
            assertTrue(html.contains("$100.00"));
            assertTrue(html.contains("26113019420001"));
            assertTrue(html.contains("Para dudas o aclaraciones"));
            assertTrue(html.contains("************9604"));
            assertTrue(PlantillaComprobante.asunto(caso.getValue()).contains("folio 5"));
            assertTrue(PlantillaComprobante.texto(caso.getValue(), MEXICO).contains("UPC: 26113019420001"));
        }
    }

    @Test
    void soloLaExitosaMuestraAutorizacionYLosDatosSeEscapan() {
        assertTrue(PlantillaComprobante.html(compra(EstadoCompra.EXITOSA, null, null), MEXICO).contains("100074211"));
        var rara = new ComprobanteCompra("a@b.com", "<script>x</script>", EstadoCompra.RECHAZADA, 1L, null,
                "A & B", "<img src=x>", BigDecimal.ONE, null, null, null, "id", "auto", null, null, null);

        String html = PlantillaComprobante.html(rara, MEXICO);

        assertFalse(html.contains("<script>"));
        assertFalse(html.contains("<img"));
        assertTrue(html.contains("A &amp; B"));
        assertFalse(html.contains("Autorización"));
        assertFalse(html.contains("UPC"));
    }

    @Test
    void laLeyendaSinEtiquetasYSinDiagnosticosConDireccionesIp() {
        assertEquals("Aclaraciones al *264", TextoComprobante.limpiar("<b>Aclaraciones</b>\r\n al *264"));
        assertNull(TextoComprobante.limpiar("validationCompleted=false, IP=74.220.49.18"));
        assertNull(TextoComprobante.limpiar("   "));
        assertNull(TextoComprobante.limpiar(null));
    }
}
