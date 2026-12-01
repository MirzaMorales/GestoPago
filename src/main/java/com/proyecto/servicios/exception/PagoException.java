package com.proyecto.servicios.exception;

import lombok.Getter;

@Getter
public class PagoException extends RuntimeException {

    private final CodigoErrorPago error;
    /** Información adicional opcional (por ejemplo el texto devuelto por GestoPago). */
    private final String detalle;
    /** Transacción afectada, cuando ya existe y su resultado puede cambiar (para consultarla con POST /pagos/estado). */
    private final Long idTransaccion;

    public PagoException(CodigoErrorPago error) {
        this(error, null);
    }

    public PagoException(CodigoErrorPago error, String detalle) {
        this(error, detalle, null);
    }

    /** Código de respuesta de GestoPago (por ejemplo "55"), cuando el rechazo viene del proveedor. */
    private final String codigoProveedor;
    /** Datos del comprobante, cuando la compra alcanzó a registrarse. */
    private String upc;
    private String leyenda;

    public PagoException(CodigoErrorPago error, String detalle, Long idTransaccion) {
        this(error, detalle, idTransaccion, null);
    }

    public PagoException(CodigoErrorPago error, String detalle, Long idTransaccion, String codigoProveedor) {
        super(error.getMensaje());
        this.error = error;
        this.detalle = detalle;
        this.idTransaccion = idTransaccion;
        this.codigoProveedor = codigoProveedor;
    }

    /** Añade el UPC y la leyenda del producto para que el cliente los vea aunque la compra no sea exitosa. */
    public PagoException conComprobante(String upc, String leyenda) {
        this.upc = upc;
        this.leyenda = leyenda;
        return this;
    }
}
