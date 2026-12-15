package fideburguesas.comun.modelo;

import java.io.Serializable;
public class LineaPedido implements Serializable {
    private static final long serialVersionUID = 1L;
    private final ItemMenu item; private int cantidad; private final double precioUnitario;
    public LineaPedido(ItemMenu item, int cantidad) { this.item = item; this.cantidad = cantidad; this.precioUnitario = item.getPrecio(); }
    private LineaPedido(ItemMenu item, int cantidad, double precioUnitario) {
        this.item = item; this.cantidad = cantidad; this.precioUnitario = precioUnitario;
    }
    /** Reconstruye una línea guardada (con el precio que tenía cuando se vendió). */
    public static LineaPedido restaurar(ItemMenu item, int cantidad, double precioUnitario) {
        return new LineaPedido(item, cantidad, precioUnitario);
    }
    public double getPrecioUnitario() { return precioUnitario; }
    void sumar(int c) { cantidad += c; }
    public ItemMenu getItem() { return item; }
    public int getCantidad() { return cantidad; }
    public double getSubtotal() { return precioUnitario * cantidad; }
}