package com.proyecto.servicios.service;

import java.util.regex.Pattern;

/** Limpia la leyenda que se muestra en el comprobante (pantalla y correo). */
public final class TextoComprobante {

    private static final int LARGO_MAXIMO = 600;
    private static final Pattern DIRECCION_IP = Pattern.compile("\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b");

    private TextoComprobante() {
    }

    /**
     * Sin etiquetas ni caracteres de control. Si el texto trae direcciones IP es un diagnóstico técnico del
     * proveedor y no se muestra al cliente (queda solo en la bitácora).
     */
    public static String limpiar(String texto) {
        if (texto == null || DIRECCION_IP.matcher(texto).find()) {
            return null;
        }
        String limpio = texto
                .replaceAll("<[^>]*>", " ")
                .replaceAll("[\\p{Cntrl}<>{}\\uFFFD]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (limpio.isEmpty()) {
            return null;
        }
        return limpio.length() > LARGO_MAXIMO ? limpio.substring(0, LARGO_MAXIMO).trim() + "…" : limpio;
    }
}
