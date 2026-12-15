package fideburguesas.comun.modelo;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import fideburguesas.comun.FideException;

public class Pedido implements Serializable {
    private static final long serialVersionUID = 1L;
    private int numero;
    private final LocalDateTime fechaHora;
    private volatile EstadoPedido estado = EstadoPedido.PENDIENTE;
    private String cliente = "Cliente general";
    private final String cajero;
    private final String sucursal;
    private String tipo = "Para llevar";
    private String notas = "";
    private String correo = "";
    private LocalDateTime horaPreparacion, horaListo;
    private final List<LineaPedido> lineas = new ArrayList<>();

    public Pedido(String cajero, String sucursal) { this(cajero, sucursal, LocalDateTime.now()); }

    private Pedido(String cajero, String sucursal, LocalDateTime fechaHora) {
        this.fechaHora = fechaHora;
        this.cajero = cajero;
        this.sucursal = (sucursal == null || sucursal.isBlank()) ? "Sin sucursal" : sucursal.trim();
    }

    /** Reconstruye un pedido guardado en la base de datos. */
    public static Pedido restaurar(int numero, LocalDateTime fechaHora, EstadoPedido estado, String cliente,
                                   String correo, String cajero, String sucursal, String tipo, String notas,
                                   LocalDateTime horaPreparacion, LocalDateTime horaListo, List<LineaPedido> lineas) {
        Pedido p = new Pedido(cajero, sucursal, fechaHora);
        p.numero = numero;
        p.estado = estado;
        p.cliente = cliente;
        p.correo = correo == null ? "" : correo;
        p.tipo = tipo;
        p.notas = notas == null ? "" : notas;
        p.horaPreparacion = horaPreparacion;
        p.horaListo = horaListo;
        p.lineas.addAll(lineas);
        return p;
    }

    public Pedido(String cajero) { this(cajero, "Sin sucursal"); }

    public void agregarLinea(ItemMenu item, int cantidad) throws FideException {
        if (cantidad <= 0) throw new FideException("La cantidad debe ser positiva.");
        if (!item.isDisponible()) throw new FideException(item.getNombre() + " no está disponible.");
        for (LineaPedido l : lineas)
            if (l.getItem().getId() == item.getId()) { l.sumar(cantidad); return; }
        lineas.add(new LineaPedido(item, cantidad));
    }
    /** Suma o resta unidades a una línea (mínimo 1, máximo 99). */
    public void cambiarCantidad(int indice, int delta) {
        if (indice < 0 || indice >= lineas.size()) return;
        LineaPedido l = lineas.get(indice);
        int nueva = l.getCantidad() + delta;
        if (nueva >= 1 && nueva <= 99) l.sumar(delta);
    }

    public void quitarLinea(int indice) { if (indice >= 0 && indice < lineas.size()) lineas.remove(indice); }
    public double getTotal() { return lineas.stream().mapToDouble(LineaPedido::getSubtotal).sum(); }

    public void cambiarEstado(EstadoPedido nuevo) throws FideException {
        if (!estado.puedePasarA(nuevo)) throw new FideException("No se puede pasar de " + estado + " a " + nuevo + ".");
        estado = nuevo;
        if (nuevo == EstadoPedido.EN_PREPARACION) horaPreparacion = LocalDateTime.now();
        if (nuevo == EstadoPedido.LISTO) horaListo = LocalDateTime.now();
    }
    public List<LineaPedido> getLineas() { return Collections.unmodifiableList(lineas); }
    /** Copia el estado que el servidor decidió (número, estado, horas, cliente) a esta copia local. */
    public void copiarEstadoDe(Pedido otro) {
        this.numero = otro.numero;
        this.estado = otro.estado;
        this.cliente = otro.cliente;
        this.correo = otro.correo;
        this.horaPreparacion = otro.horaPreparacion;
        this.horaListo = otro.horaListo;
    }
    public int getNumero() { return numero; }
    public void setNumero(int n) { numero = n; }
    public LocalDateTime getFechaHora() { return fechaHora; }
    public EstadoPedido getEstado() { return estado; }
    public String getCliente() { return cliente; }
    public void setCliente(String c) { if (c != null && !c.isBlank()) cliente = c.trim(); }
    public String getCajero() { return cajero; }
    public String getTipo() { return tipo == null || tipo.isBlank() ? "Para llevar" : tipo; }
    public void setTipo(String t) { if (t != null && !t.isBlank()) tipo = t.trim(); }
    public String getCorreo() { return correo == null ? "" : correo; }
    public void setCorreo(String c) { correo = c == null ? "" : c.trim(); }
    public String getNotas() { return notas == null ? "" : notas; }
    public void setNotas(String n) { notas = n == null ? "" : n.trim(); }
    public LocalDateTime getHoraPreparacion() { return horaPreparacion; }
    public LocalDateTime getHoraListo() { return horaListo; }
    public String getSucursal() { return sucursal == null ? "Sin sucursal" : sucursal; }

    @Override public String toString() {
        StringBuilder sb = new StringBuilder(String.format("#%04d | %tR | %s | ", numero, fechaHora, estado));
        for (LineaPedido l : lineas) sb.append(l.getCantidad()).append("x ").append(l.getItem().getNombre()).append(", ");
        return sb.toString().replaceAll(", $", "");
    }
}