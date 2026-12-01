package com.proyecto.servicios.model.response;

import com.proyecto.servicios.model.EstadoCompra;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Compra exitosa del historial (la lista y el detalle usan la misma estructura). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompraResponse {

    /** Referencia de la transacción en este sistema. */
    private Long idTransaccion;
    /** Fecha y hora en que GestoPago confirmó la compra. */
    private OffsetDateTime fecha;
    private Integer idProducto;
    private Integer idServicio;
    private String producto;
    /** Teléfono, número de contrato o referencia que se pagó. */
    private String referencia;
    private BigDecimal monto;
    private BigDecimal comision;
    /** Identificador de la transacción en GestoPago. */
    private String idTxGestoPago;
    private String numAutorizacion;
    /** Cuenta con la que se pagó, enmascarada (solo los últimos 4 dígitos). */
    private String cuenta;
    private String estatus;
    /** Resultado para el cliente: EXITOSA, RECHAZADA o PENDIENTE. */
    private EstadoCompra estadoCompra;
    /** Explicación para el cliente cuando la compra no fue exitosa (sin datos internos). */
    private String motivo;
    /** Código único de la operación (UPC) enviado a GestoPago. */
    private String upc;
    /** Leyenda del producto (aclaraciones y condiciones). */
    private String leyenda;
}
