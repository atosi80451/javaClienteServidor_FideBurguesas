package fideburguesas.comun.modelo;

import java.io.Serializable;
import java.time.LocalDateTime;

import fideburguesas.comun.FideException;
public class Factura implements Serializable {
    private static final long serialVersionUID = 1L;
    public static final double IVA = 0.13;
    private final int numero; private final Pedido pedido; private final LocalDateTime fecha;
    private final double subtotal, impuesto, total, recibido, vuelto; private final String metodoPago;
    public Factura(int numero, Pedido pedido, String metodoPago, double recibido) throws FideException {
        this.numero = numero; this.pedido = pedido; this.metodoPago = metodoPago; this.fecha = LocalDateTime.now();
        this.total = pedido.getTotal(); this.subtotal = total / (1 + IVA); this.impuesto = total - subtotal;
        if (recibido < total) throw new FideException("El monto recibido es menor al total.");
        this.recibido = recibido; this.vuelto = recibido - total;
    }
    private Factura(int numero, Pedido pedido, LocalDateTime fecha, double subtotal, double impuesto, double total,
                    double recibido, double vuelto, String metodoPago) {
        this.numero = numero; this.pedido = pedido; this.fecha = fecha; this.subtotal = subtotal;
        this.impuesto = impuesto; this.total = total; this.recibido = recibido; this.vuelto = vuelto;
        this.metodoPago = metodoPago;
    }
    /** Reconstruye una factura guardada en la base de datos. */
    public static Factura restaurar(int numero, Pedido pedido, LocalDateTime fecha, double subtotal, double impuesto,
                                    double total, double recibido, double vuelto, String metodoPago) {
        return new Factura(numero, pedido, fecha, subtotal, impuesto, total, recibido, vuelto, metodoPago);
    }
    public int getNumero() { return numero; }
    public Pedido getPedido() { return pedido; }
    public LocalDateTime getFecha() { return fecha; }
    public double getSubtotal() { return subtotal; }
    public double getImpuesto() { return impuesto; }
    public double getTotal() { return total; }
    public double getRecibido() { return recibido; }
    public double getVuelto() { return vuelto; }
    public String getMetodoPago() { return metodoPago; }
}