package fideburguesas.comun;

import fideburguesas.comun.modelo.Factura;
import fideburguesas.comun.modelo.LineaPedido;
import fideburguesas.comun.modelo.Pedido;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Contenido del tiquete de factura: lo comparten la vista previa, el archivo .txt y el PDF. */
public final class Ticket {
    public static final int ANCHO = 40;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm");

    private Ticket() {}

    public static String numero(int n) { return String.format("FB-%06d", n); }

    public static String dinero(double d) { return String.format(Locale.US, "CRC %,.0f", d); }

    private static String centrar(String t) {
        return " ".repeat(Math.max(0, ANCHO - t.length()) / 2) + t;
    }

    private static String par(String izq, String der) {
        return izq + " ".repeat(Math.max(1, ANCHO - izq.length() - der.length())) + der;
    }

    private static String cifra(double d) { return String.format(Locale.US, "%,.0f", d); }

    /** Tiquete de una factura ya emitida. */
    public static List<List<String>> secciones(Factura f) {
        Pedido p = f.getPedido();
        String cliente = p.getCliente().equals("Cliente general") ? "" : p.getCliente();
        return secciones(p, cliente, p.getCorreo(), numero(f.getNumero()), f.getFecha(),
                f.getMetodoPago(), f.getRecibido(), true);
    }

    /** Secciones del tiquete: encabezado, datos, detalle, totales, pago, estado y pie. */
    public static List<List<String>> secciones(Pedido p, String cliente, String correo, String numero,
                                               LocalDateTime fecha, String metodo, double recibido, boolean emitida) {
        List<List<String>> s = new ArrayList<>();
        s.add(List.of(centrar("FIDEBURGUESAS"), centrar("FACTURA"), centrar("N.º " + numero)));

        List<String> datos = new ArrayList<>();
        datos.add("Fecha: " + fecha.format(FECHA));
        datos.add("Sucursal: " + p.getSucursal());
        datos.add("Cajero: " + p.getCajero());
        datos.add(String.format("Pedido: #%04d", p.getNumero()));
        datos.add("Consumo: " + p.getTipo());
        datos.add("Cliente: " + (cliente == null || cliente.isBlank() ? "Sin registrar" : cliente));
        if (correo != null && !correo.isBlank()) datos.add("Correo: " + correo);
        s.add(datos);

        List<String> tabla = new ArrayList<>();
        tabla.add(String.format("%-16s %4s %8s %9s", "PRODUCTO", "CANT", "P.UNIT", "IMPORTE"));
        for (LineaPedido l : p.getLineas()) {
            String nombre = l.getItem().getNombre();
            String numeros = String.format("%4d %8s %9s", l.getCantidad(),
                    cifra(l.getSubtotal() / l.getCantidad()), cifra(l.getSubtotal()));
            if (nombre.length() <= 16) tabla.add(String.format("%-16s %s", nombre, numeros));
            else {
                tabla.add(nombre.length() <= ANCHO ? nombre : nombre.substring(0, ANCHO - 1) + "…");
                tabla.add(String.format("%-16s %s", "", numeros));
            }
        }
        s.add(tabla);

        double total = p.getTotal(), sub = total / (1 + Factura.IVA);
        s.add(List.of(par("Subtotal", dinero(sub)), par("IVA 13% (incluido)", dinero(total - sub)),
                par("TOTAL", dinero(total))));

        List<String> pago = new ArrayList<>();
        pago.add(par("Método de pago", metodo));
        if ("Efectivo".equals(metodo)) {
            pago.add(par("Recibido", dinero(recibido)));
            pago.add(par("Cambio", dinero(Math.max(0, recibido - total))));
        } else {
            pago.add(par("Monto cobrado", dinero(total)));
        }
        s.add(pago);

        s.add(List.of(centrar(emitida ? "ESTADO: FACTURADO" : "ESTADO: POR COBRAR")));

        List<String> pie = new ArrayList<>();
        pie.add(centrar("¡Gracias por su visita!"));
        if (emitida) pie.add(centrar("Archivo " + numero + ".pdf"));
        pie.add(centrar("Montos en colones (CRC)."));
        pie.add(centrar("IVA 13% incluido en los precios."));
        pie.add(centrar("Muestra sin validez fiscal."));
        s.add(pie);
        return s;
    }

    /** Todas las secciones como líneas de texto, separadas por una raya. */
    public static List<String> plano(List<List<String>> secciones) {
        List<String> r = new ArrayList<>();
        for (int i = 0; i < secciones.size(); i++) {
            if (i > 0) r.add("-".repeat(ANCHO));
            r.addAll(secciones.get(i));
        }
        return r;
    }
}