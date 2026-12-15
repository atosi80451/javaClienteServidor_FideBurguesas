package fideburguesas.cliente.ui;

import fideburguesas.comun.FideException;
import fideburguesas.comun.modelo.Cajero;
import fideburguesas.comun.modelo.Combo;
import fideburguesas.comun.modelo.EstadoPedido;
import fideburguesas.comun.modelo.LineaPedido;
import fideburguesas.comun.modelo.Pedido;
import fideburguesas.comun.modelo.Producto;
import fideburguesas.comun.modelo.Usuario;
import fideburguesas.cliente.red.RepositorioRemoto;

import java.awt.*;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import javax.swing.*;

public class CocinaPanel extends Estilo {
    private static final Color OSCURO = new Color(0x2B2420), OSCURO2 = new Color(0x3A302A);
    private static final Color AMBAR = new Color(0x8A5A12), AMBAR_SUAVE = new Color(0xFBEFD2), VERDE_OSC = new Color(0x2E6B4F);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter HORA_SEG = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.forLanguageTag("es"));

    private final String sucursal;
    private final BlockingQueue<Pedido> cola;
    private final Thread hilo;
    private final javax.swing.Timer timer;

    private final JLabel fecha = texto("", 14, new Color(0xD9CFC4), false);
    private final JLabel sincro = texto("", 11, new Color(0xD9CFC4), false);
    private final JLabel reloj = texto("", 32, Color.WHITE, true);
    private final JLabel subtitulo = texto("", 13, GRIS, false);
    private final JLabel turno = texto("", 14, TEXTO, true);
    private final Columna[] columnas = {new Columna(), new Columna(), new Columna()};
    private final JLabel[] contadores = {texto("0", 13, Color.WHITE, true), texto("0", 13, Color.WHITE, true), texto("0", 13, Color.WHITE, true)};
    private final Map<Pedido, JLabel> tiempos = new HashMap<>();
    private String firmaActual = "";

    public CocinaPanel(Usuario u) {
        sucursal = u instanceof Cajero c ? c.getSucursal() : null;
        setLayout(new BorderLayout());
        setBackground(CREMA);
        add(encabezado(u), BorderLayout.NORTH);
        add(tablero());

        RepositorioRemoto repo = RepositorioRemoto.get();
        cola = repo.abrirMonitor();
        hilo = new Thread(() -> {
            try {
                while (true) {
                    cola.take();
                    SwingUtilities.invokeLater(this::actualizar);
                }
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, "hilo-cocina");
        hilo.setDaemon(true);
        hilo.start();

        timer = new javax.swing.Timer(1000, e -> actualizar());
        timer.start();
        actualizar();
    }

    private static class Columna extends JPanel implements Scrollable {
        Columna() { setLayout(new BoxLayout(this, BoxLayout.Y_AXIS)); setOpaque(false); }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 16; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return 80; }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }
   
    private JPanel encabezado(Usuario u) {
        JPanel p = new JPanel(new BorderLayout(16, 0));
        p.setBackground(OSCURO);
        p.setBorder(BorderFactory.createEmptyBorder(14, 24, 14, 24));

        Tarjeta logo = new Tarjeta(ROJO, null, 12);
        logo.setPreferredSize(new Dimension(44, 44));
        logo.setLayout(new GridBagLayout());
        logo.add(texto("🍔", 20, Color.WHITE, false));
        JPanel nombres = new JPanel();
        nombres.setOpaque(false);
        nombres.setLayout(new BoxLayout(nombres, BoxLayout.Y_AXIS));
        nombres.add(izq(texto("FideBurguesas", 18, Color.WHITE, true)));
        nombres.add(izq(texto("BUENA COMIDA. BUEN SERVICIO.", 9, new Color(0xB8ACA2), false)));
        JPanel marca = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        marca.setOpaque(false);
        marca.add(logo);
        marca.add(nombres);
        p.add(marca, BorderLayout.WEST);

        String lugar = sucursal == null ? "TODAS LAS SUCURSALES" : sucursal.toUpperCase();
        JPanel linea1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        linea1.setOpaque(false);
        linea1.add(texto("COCINA · " + lugar, 17, Color.WHITE, true));
        linea1.add(fecha);
        Tarjeta pastilla = new Tarjeta(OSCURO2, null, 20);
        pastilla.setLayout(new BorderLayout());
        pastilla.setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 10));
        JLabel auto = texto("●  Actualización automática", 11, new Color(0xE9DFD3), true);
        pastilla.add(auto);
        JPanel linea2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        linea2.setOpaque(false);
        linea2.add(pastilla);
        linea2.add(sincro);
        JPanel centro = new JPanel();
        centro.setOpaque(false);
        centro.setLayout(new BoxLayout(centro, BoxLayout.Y_AXIS));
        centro.add(izq(linea1));
        centro.add(Box.createVerticalStrut(4));
        centro.add(izq(linea2));
        p.add(centro);
  
        JPanel info = new JPanel();
        info.setOpaque(false);
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
        info.add(texto("Cocinero: " + u.getNombre(), 11, new Color(0xD9CFC4), false));
        info.add(texto("Sucursal: " + (sucursal == null ? "Todas" : sucursal), 11, new Color(0xD9CFC4), false));
        JPanel derecha = new JPanel(new FlowLayout(FlowLayout.RIGHT, 16, 0));
        derecha.setOpaque(false);
        derecha.add(info);
        derecha.add(reloj);
        p.add(derecha, BorderLayout.EAST);
        return p;
    }

    private JPanel tablero() {
        JPanel cuerpo = new JPanel(new BorderLayout(0, 18));
        cuerpo.setBackground(CREMA);
        cuerpo.setBorder(BorderFactory.createEmptyBorder(20, 24, 18, 24));

        JPanel titulos = new JPanel(new BorderLayout());
        titulos.setOpaque(false);
        JPanel izquierda = new JPanel();
        izquierda.setOpaque(false);
        izquierda.setLayout(new BoxLayout(izquierda, BoxLayout.Y_AXIS));
        izquierda.add(izq(texto("Pedidos en cocina", 28, TEXTO, true)));
        izquierda.add(Box.createVerticalStrut(4));
        izquierda.add(izq(subtitulo));
        titulos.add(izquierda);
        titulos.add(turno, BorderLayout.EAST);
        cuerpo.add(titulos, BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(1, 3, 18, 0));
        grid.setOpaque(false);
        grid.add(columna(0, "PENDIENTE", ROJO));
        grid.add(columna(1, "EN PREPARACIÓN", AMBAR));
        grid.add(columna(2, "LISTO", VERDE_OSC));
        cuerpo.add(grid);
        return cuerpo;
    }

    private JPanel columna(int i, String titulo, Color color) {
        JPanel p = new JPanel(new BorderLayout(0, 12));
        p.setOpaque(false);

        Tarjeta badge = new Tarjeta(color, null, 100);
        badge.setPreferredSize(new Dimension(28, 28));
        badge.setLayout(new GridBagLayout());
        badge.add(contadores[i]);
        JPanel badgeWrap = new JPanel(new GridBagLayout());
        badgeWrap.setOpaque(false);
        badgeWrap.add(badge);

        JPanel cab = new JPanel(new BorderLayout());
        cab.setOpaque(false);
        cab.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 3, 0, color),
                BorderFactory.createEmptyBorder(0, 0, 8, 0)));
        cab.add(texto(titulo, 18, TEXTO, true), BorderLayout.WEST);
        cab.add(badgeWrap, BorderLayout.EAST);
        p.add(cab, BorderLayout.NORTH);

        JScrollPane sp = new JScrollPane(columnas[i], ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sp.setBorder(null);
        sp.getViewport().setBackground(CREMA);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        p.add(sp);
        return p;
    }

    private boolean visible(Pedido p) {
        EstadoPedido e = p.getEstado();
        boolean activo = e == EstadoPedido.PENDIENTE || e == EstadoPedido.EN_PREPARACION || e == EstadoPedido.LISTO;
        return activo && (sucursal == null || sucursal.equals(p.getSucursal()));
    }

    private static String nombreTurno(int hora) {
        if (hora < 11) return "Turno de mañana";
        if (hora < 15) return "Turno de almuerzo";
        if (hora < 18) return "Turno de tarde";
        return "Turno de cena";
    }

    private void actualizar() {
        LocalDateTime ahora = LocalDateTime.now();
        reloj.setText(ahora.format(HORA));
        fecha.setText(ahora.format(FECHA));
        sincro.setText("Última sinc: " + ahora.format(HORA_SEG));
        turno.setText("🍳  " + nombreTurno(ahora.getHour()));

        List<Pedido> activos = new ArrayList<>();
        for (Pedido p : RepositorioRemoto.get().pedidos()) if (visible(p)) activos.add(p);
        activos.sort(Comparator.comparing(Pedido::getFechaHora)); // más antiguo primero

        StringBuilder firma = new StringBuilder();
        for (Pedido p : activos) firma.append(p.getNumero()).append(':').append(p.getEstado()).append(reciente(p) ? "*" : "").append(';');
        if (!firma.toString().equals(firmaActual)) { // solo se redibuja cuando algo cambió
            firmaActual = firma.toString();
            reconstruir(activos, ahora);
        }
        for (Map.Entry<Pedido, JLabel> e : tiempos.entrySet()) e.getValue().setText(duracion(e.getKey(), ahora));
    }

    private void reconstruir(List<Pedido> activos, LocalDateTime ahora) {
        tiempos.clear();
        int[] n = new int[3];
        for (Columna c : columnas) c.removeAll();
        for (Pedido p : activos) {
            int col = p.getEstado() == EstadoPedido.PENDIENTE ? 0 : p.getEstado() == EstadoPedido.EN_PREPARACION ? 1 : 2;
            columnas[col].add(izq(tarjetaPedido(p, ahora)));
            columnas[col].add(Box.createVerticalStrut(14));
            n[col]++;
        }
        for (int i = 0; i < 3; i++) {
            contadores[i].setText(String.valueOf(n[i]));
            columnas[i].add(Box.createVerticalGlue());
            columnas[i].revalidate();
            columnas[i].repaint();
        }
        subtitulo.setText((activos.size() == 1 ? "1 pedido activo" : activos.size() + " pedidos activos")
                + " · Más antiguo primero · Cambios comunicados a caja");
    }

    private static boolean reciente(Pedido p) {
        LocalDateTime t = p.getEstado() == EstadoPedido.LISTO ? p.getHoraListo()
                : p.getEstado() == EstadoPedido.EN_PREPARACION ? p.getHoraPreparacion() : null;
        return t != null && Duration.between(t, LocalDateTime.now()).getSeconds() < 30;
    }

    private static String duracion(Pedido p, LocalDateTime ahora) {
        LocalDateTime fin = p.getEstado() == EstadoPedido.LISTO && p.getHoraListo() != null ? p.getHoraListo() : ahora;
        long s = Math.max(0, Duration.between(p.getFechaHora(), fin).getSeconds());
        return String.format("◷ %02d:%02d", s / 60, s % 60);
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private Tarjeta tarjetaPedido(Pedido p, LocalDateTime ahora) {
        EstadoPedido est = p.getEstado();
        Color color = est == EstadoPedido.PENDIENTE ? ROJO : est == EstadoPedido.EN_PREPARACION ? AMBAR : VERDE_OSC;

        Tarjeta t = new Tarjeta(Color.WHITE, BORDE, 14);
        t.setLayout(new BoxLayout(t, BoxLayout.Y_AXIS));
        t.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));

        if (reciente(p)) {
            Tarjeta etiqueta = new Tarjeta(AMBAR_SUAVE, null, 20);
            etiqueta.setLayout(new BorderLayout());
            etiqueta.setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 10));
            etiqueta.add(texto("●  Cambio comunicado a caja", 11, AMBAR, true));
            JPanel wrap = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            wrap.setOpaque(false);
            wrap.add(etiqueta);
            wrap.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
            t.add(izq(wrap));
            t.add(Box.createVerticalStrut(8));
        }

        JLabel tiempo = texto(duracion(p, ahora), 22, color, true);
        tiempos.put(p, tiempo);
        JPanel fila1 = new JPanel(new BorderLayout());
        fila1.setOpaque(false);
        fila1.add(texto(String.format("#%04d", p.getNumero()), 26, TEXTO, true), BorderLayout.WEST);
        fila1.add(tiempo, BorderLayout.EAST);
        fila1.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        t.add(izq(fila1));
        t.add(Box.createVerticalStrut(6));

        JPanel fila2 = new JPanel(new BorderLayout());
        fila2.setOpaque(false);
        fila2.add(texto(p.getTipo(), 13, TEXTO, true), BorderLayout.WEST);
        fila2.add(texto(p.getFechaHora().format(HORA), 12, GRIS, false), BorderLayout.EAST);
        fila2.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));
        t.add(izq(fila2));
        t.add(Box.createVerticalStrut(8));
        JSeparator sep = new JSeparator();
        sep.setForeground(BORDE);
        sep.setMaximumSize(new Dimension(Integer.MAX_VALUE, 2));
        t.add(izq(sep));
        t.add(Box.createVerticalStrut(8));

        for (LineaPedido l : p.getLineas()) t.add(izq(filaItem(l)));

        if (!p.getNotas().isBlank()) {
            Tarjeta nota = new Tarjeta(AMBAR_SUAVE, null, 8);
            nota.setLayout(new BorderLayout());
            nota.setBorder(BorderFactory.createEmptyBorder(9, 12, 9, 12));
            nota.add(texto("<html><body style='width:200px'>📝  " + esc(p.getNotas()) + "</body></html>", 13, AMBAR, true));
            nota.setMaximumSize(new Dimension(Integer.MAX_VALUE, 90));
            t.add(Box.createVerticalStrut(6));
            t.add(izq(nota));
        }

        if (est == EstadoPedido.LISTO && p.getHoraListo() != null) {
            Tarjeta listo = new Tarjeta(VERDE_SUAVE, null, 8);
            listo.setLayout(new BorderLayout());
            listo.setBorder(BorderFactory.createEmptyBorder(9, 12, 9, 12));
            listo.add(texto("✔  Listo desde las " + p.getHoraListo().format(HORA) + ".", 13, VERDE_OSC, true));
            listo.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
            t.add(Box.createVerticalStrut(6));
            t.add(izq(listo));
        }

        JButton boton;
        if (est == EstadoPedido.PENDIENTE) {
            boton = new Boton("🔥  Iniciar preparación", 1);
            boton.addActionListener(e -> cambiar(p, EstadoPedido.EN_PREPARACION));
        } else if (est == EstadoPedido.EN_PREPARACION) {
            boton = new Boton("✔✔  Marcar listo", 0);
            boton.addActionListener(e -> cambiar(p, EstadoPedido.LISTO));
        } else {
            boton = new Boton("✓  Estado: LISTO", 1);
        }
        boton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        t.add(Box.createVerticalStrut(10));
        t.add(izq(boton));
        return t;
    }

    private JPanel filaItem(LineaPedido l) {
        Tarjeta cantidad = new Tarjeta(new Color(0xF0ECE6), null, 8);
        cantidad.setPreferredSize(new Dimension(34, 34));
        cantidad.setLayout(new GridBagLayout());
        cantidad.add(texto(String.valueOf(l.getCantidad()), 16, TEXTO, true));
        JPanel cantWrap = new JPanel(new GridBagLayout());
        cantWrap.setOpaque(false);
        cantWrap.add(cantidad);

        JPanel textos = new JPanel();
        textos.setOpaque(false);
        textos.setLayout(new BoxLayout(textos, BoxLayout.Y_AXIS));
        textos.add(izq(texto(l.getItem().getNombre(), 17, TEXTO, true)));
        if (l.getItem() instanceof Combo c) {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<Producto, Integer> e : c.getComposicion().entrySet())
                sb.append(e.getValue() * l.getCantidad()).append(' ').append(esc(e.getKey().getNombre())).append(" + ");
            String det = sb.substring(0, sb.length() - 3);
            textos.add(izq(texto("<html><body style='width:210px'>" + det + "</body></html>", 12, GRIS, false)));
        }

        JPanel fila = new JPanel(new BorderLayout(12, 0));
        fila.setOpaque(false);
        fila.setBorder(BorderFactory.createEmptyBorder(5, 0, 5, 0));
        fila.add(cantWrap, BorderLayout.WEST);
        fila.add(textos);
        return fila;
    }

    private void cambiar(Pedido p, EstadoPedido nuevo) {
        try { RepositorioRemoto.get().cambiarEstadoPedido(p, nuevo); }
        catch (FideException e) { Ui.error(this, e); }
        actualizar();
    }

    public void detener() {
        hilo.interrupt();
        timer.stop();
        RepositorioRemoto.get().cerrarMonitor(cola);
    }
}