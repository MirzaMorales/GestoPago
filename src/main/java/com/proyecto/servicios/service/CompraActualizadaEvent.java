package com.proyecto.servicios.service;

/** Una compra cambió a exitosa, rechazada o pendiente: se avisa al cliente cuando el cambio ya quedó guardado. */
public record CompraActualizadaEvent(Long transaccionId) {
}
