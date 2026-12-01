package com.proyecto.servicios.service.correo;

import com.proyecto.servicios.entity.Cliente;
import com.proyecto.servicios.entity.TransaccionPago;
import com.proyecto.servicios.entity.gestopago.ProductoEntity;
import com.proyecto.servicios.exception.CodigoErrorPago;
import com.proyecto.servicios.exception.SugerenciasPago;
import com.proyecto.servicios.model.EstadoCompra;
import com.proyecto.servicios.repositorys.TransaccionPagoRepository;
import com.proyecto.servicios.repositorys.gestopago.ProductoRepository;
import com.proyecto.servicios.service.Impl.HistorialServiceImpl;
import com.proyecto.servicios.service.TextoComprobante;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** Reúne los datos de una compra para su comprobante. */
@Service
public class ComprobanteService {

    private final TransaccionPagoRepository transacciones;
    private final ProductoRepository productos;

    public ComprobanteService(TransaccionPagoRepository transacciones, ProductoRepository productos) {
        this.transacciones = transacciones;
        this.productos = productos;
    }

    @Transactional(readOnly = true)
    public Optional<ComprobanteCompra> de(Long transaccionId) {
        return transacciones.findById(transaccionId).map(this::armar);
    }

    private ComprobanteCompra armar(TransaccionPago t) {
        Cliente cliente = t.getCuenta().getCliente();
        ProductoEntity producto = productos.findById(t.getIdProducto()).orElse(null);
        EstadoCompra estado = EstadoCompra.de(t.getEstatus());
        String codigo = HistorialServiceImpl.codigoProveedor(t);
        String sugerencia = switch (estado) {
            case EXITOSA -> null;
            case RECHAZADA -> SugerenciasPago.para(
                    codigo != null ? CodigoErrorPago.GESTOPAGO_RECHAZADO : CodigoErrorPago.GESTOPAGO_NO_DISPONIBLE, codigo);
            default -> SugerenciasPago.para(CodigoErrorPago.GESTOPAGO_TIMEOUT, null);
        };
        return new ComprobanteCompra(
                cliente.getCorreo(),
                cliente.getNombre(),
                estado,
                t.getId(),
                t.getUpc(),
                producto != null ? producto.getProducto() : "Producto " + t.getIdProducto(),
                t.getTelefonoReferencia(),
                t.getMonto(),
                t.getGpComision(),
                HistorialServiceImpl.enmascarar(t.getCuenta().getNumeroCuenta()),
                t.getFechaResolucion() != null ? t.getFechaResolucion() : t.getFechaCreacion(),
                t.getGpIdTx(),
                t.getGpNumAutorizacion(),
                HistorialServiceImpl.motivo(t),
                sugerencia,
                producto != null ? TextoComprobante.limpiar(producto.getLegend()) : null);
    }
}
