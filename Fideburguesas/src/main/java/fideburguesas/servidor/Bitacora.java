package fideburguesas.servidor;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public final class Bitacora {
    public enum Tipo {
        SERVIDOR("Servidor"), RED("Red"), SESION("Sesiones"), ACCION("Acciones"), BD("Base de datos"), LECTURA("Lecturas");
        public final String etiqueta;
        Tipo(String etiqueta) { this.etiqueta = etiqueta; }
    }

    public record Evento(LocalDateTime hora, Tipo tipo, String origen, String detalle) { }

    private static final int MAXIMO = 5000;
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final Deque<Evento> historial = new ArrayDeque<>();
    private static final List<Consumer<Evento>> oyentes = new CopyOnWriteArrayList<>();
    private static final ThreadLocal<String> ORIGEN = ThreadLocal.withInitial(() -> "servidor");
    private static final ThreadLocal<Boolean> SOLO_LECTURA = ThreadLocal.withInitial(() -> false);
    private static volatile boolean consola = true;

    private Bitacora() {}

    public static void origen(String o) { ORIGEN.set(o); }

    public static void limpiarContexto() { ORIGEN.remove(); SOLO_LECTURA.remove(); }

    public static void soloLectura(boolean s) { SOLO_LECTURA.set(s); }

    public static void consola(boolean activa) { consola = activa; }

    public static void registrar(Tipo tipo, String detalle) { registrar(tipo, ORIGEN.get(), detalle); }

    public static void registrar(Tipo tipo, String origen, String detalle) {
        if (tipo == Tipo.BD && SOLO_LECTURA.get()) tipo = Tipo.LECTURA;
        Evento e = new Evento(LocalDateTime.now(), tipo, origen, detalle);
        synchronized (historial) {
            historial.addLast(e);
            if (historial.size() > MAXIMO) historial.removeFirst();
        }
        if (consola && tipo != Tipo.LECTURA)
            System.out.println(e.hora().format(HORA) + " [" + tipo.etiqueta + "] " + origen + " | " + detalle);
        for (Consumer<Evento> o : oyentes) o.accept(e);
    }

    public static void agregarOyente(Consumer<Evento> oyente) {
        synchronized (historial) {
            for (Evento e : historial) oyente.accept(e);
            oyentes.add(oyente);
        }
    }
}