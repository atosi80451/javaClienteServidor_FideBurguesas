package fideburguesas.cliente.ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ScrollPaneConstants;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;

import fideburguesas.cliente.red.RepositorioRemoto;
import fideburguesas.comun.FideException;
import fideburguesas.comun.modelo.Cajero;
import fideburguesas.comun.modelo.Combo;
import fideburguesas.comun.modelo.EstadoPedido;
import fideburguesas.comun.modelo.Factura;
import fideburguesas.comun.modelo.ItemMenu;
import fideburguesas.comun.modelo.LineaPedido;
import fideburguesas.comun.modelo.Pedido;
import fideburguesas.comun.modelo.Producto;
import fideburguesas.comun.modelo.Usuario;

public class CajaPanel extends Estilo implements Refrescable {
    private static final Color AMBAR = new Color(0x8A5A12), AMBAR_SUAVE = new Color(0xFBEFD2);
    private static final Color GRIS_SUAVE = new Color(0xEEEBE6), FICHA = new Color(0xF0ECE6);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final String SUBTITULO = "Toma el pedido y compártelo con cocina.";

    private final Usuario usuario;
    private final String sucursal; // null = administrador (todas las sucursales)
    private Pedido actual;
    private LocalDateTime creado;
    private boolean enLocal = true;
    private String categoriaActiva = "Todos";
    private String vistaActual = "venta";
    private List<ItemMenu> catalogo = new ArrayList<>();
    private final javax.swing.Timer timer;

    private final CardLayout vistas = new CardLayout();
    private final JPanel contenedor = new JPanel(vistas);
    private final JPanel nav = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));

    private final CampoConPista buscador = new CampoConPista("Buscar producto, combo o código...");
    private final JPanel chips = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
    private final Desplazable rejilla = new Desplazable();
    private final JLabel conteo = texto("", 11, GRIS, false);
    private final JLabel subtituloPos = texto(SUBTITULO, 13, GRIS, false);

    private final JLabel datosPedido = texto("", 11, GRIS, false);
    private final Tarjeta segLocal = segmento("En local", true);
    private final Tarjeta segLlevar = segmento("Para llevar", false);
    private final CampoConPista detalle = new CampoConPista("Mesa (opcional)");
    private final JLabel articulos = texto("0 artículos", 12, GRIS, false);
    private final Desplazable lineasPanel = new Desplazable();
    private final CampoConPista notas = new CampoConPista("Nota para cocina (opcional)");
    private final JLabel lblSubtotal = texto("", 13, TEXTO, true);
    private final JLabel lblIva = texto("", 13, TEXTO, true);
    private final JLabel lblTotal = texto("", 30, TEXTO, true);
    private final JButton btnEnviar = new Boton("🍳  Confirmar y enviar a cocina", 0);

    private final FacturaPanel facturaPanel = new FacturaPanel(() -> mostrarVista("venta"), () -> {
        nuevo();
        mostrarVista("venta");
    });

    private final DefaultTableModel mPedidos = Ui.modelo("N°", "Hora", "Cliente", "Tipo", "Total", "Estado");
    private final JTable tPedidos = new JTable(mPedidos);
    private List<Pedido> visibles = new ArrayList<>();

    public CajaPanel(Usuario u) {
        usuario = u;
        sucursal = u instanceof Cajero c ? c.getSucursal() : null;
        setLayout(new BorderLayout());
        setBackground(CREMA);
        add(barraSuperior(), BorderLayout.NORTH);
        contenedor.setBackground(CREMA);
        contenedor.add(vistaVenta(), "venta");
        contenedor.add(vistaPedidos(), "pedidos");
        contenedor.add(facturaPanel, "factura");
        add(contenedor);

        buscador.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { construirCatalogo(); }
            @Override public void removeUpdate(DocumentEvent e) { construirCatalogo(); }
            @Override public void changedUpdate(DocumentEvent e) { construirCatalogo(); }
        });
        nuevo();
        mostrarVista("venta");
        refrescar();
        timer = new javax.swing.Timer(2000, e -> cargarPedidos());
        timer.start();
    }

    public void detener() { timer.stop(); }

    private static class Desplazable extends JPanel implements Scrollable {
        Desplazable() { setOpaque(false); }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 16; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return 80; }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }

    static class CampoConPista extends JTextField {
        private String pista;
        CampoConPista(String pista) {
            this.pista = pista;
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(8, 6, 8, 6));
            setFont(new Font(FUENTE, Font.PLAIN, 13));
            setForeground(TEXTO);
            setDisabledTextColor(TEXTO);
        }
        void setPista(String p) { pista = p; repaint(); }
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getText().isEmpty()) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setColor(GRIS);
                g2.setFont(getFont());
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(pista, getInsets().left, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
                g2.dispose();
            }
        }
    }

    private static class Chip extends JButton {
        private final boolean activo;
        Chip(String texto, boolean activo) {
            super(texto);
            this.activo = activo;
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setFont(new Font(FUENTE, Font.BOLD, 12));
            setForeground(activo ? Color.WHITE : TEXTO);
            setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(activo ? TEXTO : Color.WHITE);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            if (!activo) {
                g2.setColor(BORDE_CAMPO);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static class Mas extends JButton {
        Mas() {
            super("+");
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setMargin(new Insets(0, 0, 0, 0));
            setFont(new Font(FUENTE, Font.BOLD, 17));
            setForeground(ROJO);
            setPreferredSize(new Dimension(30, 30));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(getModel().isRollover() ? new Color(0xF3D3CB) : ROJO_SUAVE);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static JButton mini(String texto) {
        JButton b = new JButton(texto);
        b.setBorderPainted(false);
        b.setContentAreaFilled(false);
        b.setFocusPainted(false);
        b.setMargin(new Insets(0, 0, 0, 0));
        b.setFont(new Font(FUENTE, Font.BOLD, 15));
        b.setForeground(ROJO);
        b.setPreferredSize(new Dimension(24, 26));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    static void fino(JScrollPane sp) {
        JScrollBar barra = sp.getVerticalScrollBar();
        barra.setPreferredSize(new Dimension(8, 0));
        barra.setUI(new javax.swing.plaf.basic.BasicScrollBarUI() {
            private JButton vacio() {
                JButton b = new JButton();
                b.setPreferredSize(new Dimension(0, 0));
                b.setMinimumSize(new Dimension(0, 0));
                b.setMaximumSize(new Dimension(0, 0));
                return b;
            }
            @Override protected JButton createDecreaseButton(int orientation) { return vacio(); }
            @Override protected JButton createIncreaseButton(int orientation) { return vacio(); }
            @Override protected void paintTrack(Graphics g, JComponent c, Rectangle r) { }
            @Override protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(BORDE_CAMPO);
                g2.fillRoundRect(r.x + 1, r.y, r.width - 2, r.height, 8, 8);
                g2.dispose();
            }
        });
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private JPanel barraSuperior() {
        JPanel p = new JPanel(new BorderLayout(16, 0));
        p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, BORDE),
                BorderFactory.createEmptyBorder(10, 24, 10, 24)));

        JPanel izquierda = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        izquierda.setOpaque(false);
        izquierda.add(texto("CAJA", 12, ROJO, true));
        izquierda.add(texto("|", 14, BORDE_CAMPO, false));
        izquierda.add(texto(sucursal == null ? "Todas las sucursales" : "Sucursal " + sucursal, 14, TEXTO, false));
        p.add(izquierda, BorderLayout.WEST);

        nav.setOpaque(false);
        p.add(nav);

        String f = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy", Locale.forLanguageTag("es")));
        f = Character.toUpperCase(f.charAt(0)) + f.substring(1);
        Tarjeta abierta = new Tarjeta(VERDE_SUAVE, null, 20);
        abierta.setLayout(new BorderLayout());
        abierta.setBorder(BorderFactory.createEmptyBorder(4, 12, 4, 12));
        abierta.add(texto("●  Caja abierta", 11, VERDE, true));
        JPanel derecha = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        derecha.setOpaque(false);
        derecha.add(texto(f, 12, GRIS, false));
        derecha.add(abierta);
        p.add(derecha, BorderLayout.EAST);
        return p;
    }

    private void construirNav() {
        nav.removeAll();
        JButton venta = new Chip("Punto de venta", vistaActual.equals("venta"));
        venta.addActionListener(e -> mostrarVista("venta"));
        JButton pedidos = new Chip("Pedidos y facturas", vistaActual.equals("pedidos"));
        pedidos.addActionListener(e -> mostrarVista("pedidos"));
        nav.add(venta);
        nav.add(pedidos);
        nav.revalidate();
        nav.repaint();
    }

    private void mostrarVista(String v) {
        vistaActual = v;
        vistas.show(contenedor, v);
        construirNav();
        if (v.equals("pedidos")) cargarPedidos();
    }

    private JPanel vistaVenta() {
        JPanel p = new JPanel(new BorderLayout(18, 0));
        p.setBackground(CREMA);
        p.setBorder(BorderFactory.createEmptyBorder(20, 24, 16, 24));
        p.add(panelCatalogo());
        p.add(panelPedido(), BorderLayout.EAST);
        return p;
    }

    private JPanel panelCatalogo() {
        JPanel p = new JPanel(new BorderLayout(0, 10));
        p.setOpaque(false);

        JPanel norte = new JPanel();
        norte.setOpaque(false);
        norte.setLayout(new BoxLayout(norte, BoxLayout.Y_AXIS));

        JPanel titulos = new JPanel();
        titulos.setOpaque(false);
        titulos.setLayout(new BoxLayout(titulos, BoxLayout.Y_AXIS));
        titulos.add(izq(texto("Punto de venta", 28, TEXTO, true)));
        titulos.add(Box.createVerticalStrut(4));
        titulos.add(izq(subtituloPos));
        JButton nuevo = new Boton("+  Nuevo pedido", 1);
        nuevo.addActionListener(e -> nuevo());
        JPanel fila = new JPanel(new BorderLayout());
        fila.setOpaque(false);
        fila.add(titulos);
        fila.add(nuevo, BorderLayout.EAST);
        norte.add(izq(fila));
        norte.add(Box.createVerticalStrut(14));

        Tarjeta busqueda = new Tarjeta(Color.WHITE, BORDE_CAMPO, 12);
        busqueda.setLayout(new BorderLayout());
        busqueda.setBorder(BorderFactory.createEmptyBorder(2, 12, 2, 12));
        busqueda.add(texto("🔍", 14, GRIS, false), BorderLayout.WEST);
        busqueda.add(buscador);
        busqueda.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        norte.add(izq(busqueda));
        norte.add(Box.createVerticalStrut(12));

        chips.setOpaque(false);
        chips.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        chips.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        norte.add(izq(chips));
        norte.add(Box.createVerticalStrut(10));

        JPanel cab = new JPanel(new BorderLayout());
        cab.setOpaque(false);
        cab.add(texto("Catálogo de la sucursal", 12, TEXTO, true), BorderLayout.WEST);
        cab.add(conteo, BorderLayout.EAST);
        cab.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
        norte.add(izq(cab));
        p.add(norte, BorderLayout.NORTH);

        rejilla.setLayout(new GridLayout(0, 3, 14, 14));
        JScrollPane sp = new JScrollPane(rejilla, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sp.setBorder(null);
        sp.getViewport().setBackground(CREMA);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        fino(sp);
        p.add(sp);

        p.add(texto("Catálogo compartido · Los no disponibles no se pueden añadir.", 11, GRIS, false), BorderLayout.SOUTH);
        return p;
    }

    private static String categoriaDe(ItemMenu it) {
        return it instanceof Combo ? "Combos" : ((Producto) it).getCategoria();
    }

    private static String plural(String cat) {
        return switch (cat) {
            case "Hamburguesa" -> "Hamburguesas";
            case "Acompañamiento" -> "Acompañamientos";
            case "Bebida" -> "Bebidas";
            case "Postre" -> "Postres";
            default -> cat;
        };
    }

    private static String codigo(ItemMenu it) {
        String pref;
        if (it instanceof Combo) pref = "CB";
        else {
            String cat = ((Producto) it).getCategoria();
            pref = cat.startsWith("Hamb") ? "HB" : cat.startsWith("Beb") ? "BE" : cat.startsWith("Acomp") ? "AC"
                    : cat.startsWith("Post") ? "PO" : cat.substring(0, Math.min(2, cat.length())).toUpperCase();
        }
        return String.format("%s-%02d", pref, it.getId());
    }

    private static String icono(ItemMenu it) {
        if (it instanceof Combo) return "🍴";
        return switch (categoriaDe(it)) {
            case "Bebida" -> "🥤";
            case "Acompañamiento" -> "🍟";
            case "Postre" -> "🍨";
            default -> "🍔";
        };
    }

    private static String descripcion(ItemMenu it) {
        if (it instanceof Combo c) {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<Producto, Integer> e : c.getComposicion().entrySet())
                sb.append(e.getValue() > 1 ? e.getValue() + "× " : "").append(e.getKey().getNombre()).append(" + ");
            return sb.substring(0, sb.length() - 3);
        }
        Producto p = (Producto) it;
        return p.getDescripcion().isBlank() ? p.getCategoria() : p.getDescripcion();
    }

    private void construirChips() {
        Set<String> claves = new LinkedHashSet<>();
        claves.add("Todos");
        boolean hayCombos = catalogo.stream().anyMatch(i -> i instanceof Combo);
        if (hayCombos) claves.add("Combos");
        for (ItemMenu it : catalogo) if (it instanceof Producto p) claves.add(p.getCategoria());
        if (!claves.contains(categoriaActiva)) categoriaActiva = "Todos";
        chips.removeAll();
        for (String clave : claves) {
            JButton chip = new Chip(clave.equals("Todos") || clave.equals("Combos") ? clave : plural(clave), clave.equals(categoriaActiva));
            chip.addActionListener(e -> { categoriaActiva = clave; construirChips(); construirCatalogo(); });
            chips.add(chip);
        }
        chips.revalidate();
        chips.repaint();
    }

    private boolean enPedido(ItemMenu it) {
        for (LineaPedido l : actual.getLineas()) if (l.getItem().getId() == it.getId()) return true;
        return false;
    }

    private void construirCatalogo() {
        rejilla.removeAll();
        String q = buscador.getText().trim().toLowerCase();
        int n = 0;
        for (ItemMenu it : catalogo) {
            boolean enCategoria = categoriaActiva.equals("Todos") || categoriaDe(it).equals(categoriaActiva);
            String texto = (it.getNombre() + " " + descripcion(it) + " " + codigo(it)).toLowerCase();
            if (!enCategoria || (!q.isEmpty() && !texto.contains(q))) continue;
            rejilla.add(tarjetaArticulo(it));
            n++;
        }
        conteo.setText(n + (n == 1 ? " artículo" : " artículos") + " · Precios en colones");
        rejilla.revalidate();
        rejilla.repaint();
    }

    private Tarjeta tarjetaArticulo(ItemMenu it) {
        boolean disponible = it.isDisponible();
        boolean seleccionado = enPedido(it);
        Tarjeta c = new Tarjeta(disponible ? Color.WHITE : GRIS_SUAVE, seleccionado ? ROJO : BORDE, 14);
        c.setLayout(new BorderLayout(0, 6));
        c.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        c.setPreferredSize(new Dimension(150, 160));

        Tarjeta icono = new Tarjeta(FICHA, null, 8);
        icono.setPreferredSize(new Dimension(32, 32));
        icono.setLayout(new GridBagLayout());
        icono.add(texto(icono(it), 15, TEXTO, false));
        JPanel iconoWrap = new JPanel(new GridBagLayout());
        iconoWrap.setOpaque(false);
        iconoWrap.add(icono);
        JPanel arriba = new JPanel(new BorderLayout());
        arriba.setOpaque(false);
        arriba.add(iconoWrap, BorderLayout.WEST);
        arriba.add(seleccionado ? texto("EN EL PEDIDO", 9, ROJO, true) : texto(codigo(it), 10, GRIS, false), BorderLayout.EAST);
        c.add(arriba, BorderLayout.NORTH);

        JPanel centro = new JPanel();
        centro.setOpaque(false);
        centro.setLayout(new BoxLayout(centro, BoxLayout.Y_AXIS));
        centro.add(izq(texto("<html><body style='width:135px'>" + esc(it.getNombre()) + "</body></html>", 14, TEXTO, true)));
        centro.add(Box.createVerticalStrut(3));
        centro.add(izq(texto("<html><body style='width:135px'>" + esc(descripcion(it)) + "</body></html>", 11, GRIS, false)));
        c.add(centro);

        JPanel pie = new JPanel(new BorderLayout());
        pie.setOpaque(false);
        pie.add(texto(Ui.money(it.getPrecio()), 17, TEXTO, true), BorderLayout.WEST);
        if (disponible) {
            Mas mas = new Mas();
            mas.addActionListener(e -> agregar(it));
            pie.add(mas, BorderLayout.EAST);
            c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            c.addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) { agregar(it); }
            });
        } else {
            pie.add(texto("No disponible", 10, GRIS, false), BorderLayout.EAST);
        }
        c.add(pie, BorderLayout.SOUTH);
        return c;
    }

    private Tarjeta segmento(String rotulo, boolean valorLocal) {
        Tarjeta t = new Tarjeta(FICHA, null, 10);
        t.setLayout(new GridBagLayout());
        JLabel l = texto(rotulo, 13, GRIS, true);
        t.add(l);
        t.putClientProperty("etiqueta", l);
        t.setPreferredSize(new Dimension(100, 34));
        t.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        t.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { cambiarTipo(valorLocal); }
        });
        return t;
    }

    private void actualizarSegmentos() {
        Tarjeta[] segs = {segLocal, segLlevar};
        boolean[] activos = {enLocal, !enLocal};
        for (int i = 0; i < 2; i++) {
            segs[i].setFondo(activos[i] ? Color.WHITE : FICHA);
            ((JLabel) segs[i].getClientProperty("etiqueta")).setForeground(activos[i] ? TEXTO : GRIS);
        }
    }

    private void cambiarTipo(boolean local) {
        enLocal = local;
        detalle.setText("");
        detalle.setPista(local ? "Mesa (opcional)" : "Nombre del cliente (opcional)");
        actualizarSegmentos();
    }

    private Tarjeta panelPedido() {
        Tarjeta p = new Tarjeta(Color.WHITE, BORDE, 16);
        p.setLayout(new BorderLayout(0, 10));
        p.setBorder(BorderFactory.createEmptyBorder(18, 20, 16, 20));
        p.setPreferredSize(new Dimension(340, 0));

        JPanel norte = new JPanel();
        norte.setOpaque(false);
        norte.setLayout(new BoxLayout(norte, BoxLayout.Y_AXIS));
        Tarjeta borrador = new Tarjeta(GRIS_SUAVE, null, 20);
        borrador.setLayout(new BorderLayout());
        borrador.setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 10));
        borrador.add(texto("●  Borrador", 11, GRIS, true));
        JPanel borradorWrap = new JPanel(new GridBagLayout());
        borradorWrap.setOpaque(false);
        borradorWrap.add(borrador);
        JPanel titulo = new JPanel(new BorderLayout());
        titulo.setOpaque(false);
        titulo.add(texto("Pedido nuevo", 22, TEXTO, true), BorderLayout.WEST);
        titulo.add(borradorWrap, BorderLayout.EAST);
        norte.add(izq(titulo));
        norte.add(Box.createVerticalStrut(4));
        norte.add(izq(datosPedido));
        norte.add(Box.createVerticalStrut(10));

        Tarjeta segmentos = new Tarjeta(FICHA, null, 12);
        segmentos.setLayout(new GridLayout(1, 2, 4, 0));
        segmentos.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        segmentos.add(segLocal);
        segmentos.add(segLlevar);
        segmentos.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
        norte.add(izq(segmentos));
        norte.add(Box.createVerticalStrut(10));

        Tarjeta campo = new Tarjeta(Color.WHITE, BORDE_CAMPO, 10);
        campo.setLayout(new BorderLayout());
        campo.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
        campo.add(detalle);
        JPanel filaDetalle = new JPanel(new BorderLayout(10, 0));
        filaDetalle.setOpaque(false);
        filaDetalle.add(campo);
        filaDetalle.add(articulos, BorderLayout.EAST);
        filaDetalle.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        norte.add(izq(filaDetalle));
        p.add(norte, BorderLayout.NORTH);

        lineasPanel.setLayout(new BoxLayout(lineasPanel, BoxLayout.Y_AXIS));
        lineasPanel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 8));
        JScrollPane sp = new JScrollPane(lineasPanel, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sp.setBorder(null);
        sp.getViewport().setBackground(Color.WHITE);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        sp.setMinimumSize(new Dimension(0, 120));
        fino(sp);
        p.add(sp);

        JPanel sur = new JPanel();
        sur.setOpaque(false);
        sur.setLayout(new BoxLayout(sur, BoxLayout.Y_AXIS));
        Tarjeta nota = new Tarjeta(AMBAR_SUAVE, null, 10);
        nota.setLayout(new BorderLayout());
        nota.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
        nota.add(texto("📝", 13, AMBAR, false), BorderLayout.WEST);
        notas.setForeground(AMBAR);
        nota.add(notas);
        nota.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        sur.add(izq(nota));
        sur.add(Box.createVerticalStrut(12));
        sur.add(izq(datoFila("Subtotal", lblSubtotal)));
        sur.add(Box.createVerticalStrut(4));
        sur.add(izq(datoFila("IVA incluido (13%)", lblIva)));
        sur.add(Box.createVerticalStrut(8));
        JPanel total = new JPanel(new BorderLayout());
        total.setOpaque(false);
        total.add(texto("Total", 17, TEXTO, true), BorderLayout.WEST);
        total.add(lblTotal, BorderLayout.EAST);
        sur.add(izq(total));
        sur.add(izq(texto("CRC · Precios con IVA incluido.", 10, GRIS, false)));
        sur.add(Box.createVerticalStrut(10));
        btnEnviar.addActionListener(e -> enviar());
        btnEnviar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
        sur.add(izq(btnEnviar));
        sur.add(Box.createVerticalStrut(8));
        Tarjeta info = new Tarjeta(Color.WHITE, BORDE_CAMPO, 10);
        info.setLayout(new GridBagLayout());
        info.add(texto("▭  Al confirmar: PENDIENTE", 12, GRIS, true));
        info.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        info.setPreferredSize(new Dimension(100, 38));
        sur.add(izq(info));
        p.add(sur, BorderLayout.SOUTH);
        return p;
    }

    private JPanel datoFila(String etiqueta, JLabel valor) {
        JPanel f = new JPanel(new BorderLayout());
        f.setOpaque(false);
        f.add(texto(etiqueta, 13, GRIS, false), BorderLayout.WEST);
        f.add(valor, BorderLayout.EAST);
        f.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
        return f;
    }

    private JPanel filaLinea(int idx, LineaPedido l) {
        ItemMenu it = l.getItem();
        JPanel f = new JPanel();
        f.setOpaque(false);
        f.setLayout(new BoxLayout(f, BoxLayout.Y_AXIS));
        f.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(idx > 0 ? 1 : 0, 0, 0, 0, BORDE),
                BorderFactory.createEmptyBorder(idx > 0 ? 10 : 2, 0, 10, 0)));

        JPanel l1 = new JPanel(new BorderLayout());
        l1.setOpaque(false);
        l1.add(texto(it.getNombre(), 13, TEXTO, true), BorderLayout.WEST);
        l1.add(texto(Ui.money(l.getSubtotal()), 13, TEXTO, true), BorderLayout.EAST);
        l1.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
        f.add(izq(l1));
        f.add(Box.createVerticalStrut(2));
        String det = descripcion(it) + (l.getCantidad() > 1 ? " · " + l.getCantidad() + " unidades" : "");
        f.add(izq(texto("<html><body style='width:230px'>" + esc(det) + "</body></html>", 11, GRIS, false)));
        f.add(Box.createVerticalStrut(6));

        JButton menos = mini("−"), mas = mini("+");
        menos.addActionListener(e -> { actual.cambiarCantidad(idx, -1); cambioEnPedido(); });
        mas.addActionListener(e -> { actual.cambiarCantidad(idx, 1); cambioEnPedido(); });
        Tarjeta stepper = new Tarjeta(Color.WHITE, BORDE_CAMPO, 8);
        stepper.setLayout(new FlowLayout(FlowLayout.CENTER, 2, 0));
        stepper.add(menos);
        stepper.add(texto(String.valueOf(l.getCantidad()), 13, TEXTO, true));
        stepper.add(mas);
        JPanel stepperWrap = new JPanel(new GridBagLayout());
        stepperWrap.setOpaque(false);
        stepperWrap.add(stepper);

        JLabel cu = texto(Ui.money(it.getPrecio()) + " c/u", 11, GRIS, false);
        cu.setHorizontalAlignment(SwingConstants.RIGHT);
        JLabel quitar = texto("Quitar", 11, ROJO, true);
        quitar.setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 0));
        quitar.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        quitar.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { actual.quitarLinea(idx); cambioEnPedido(); }
        });
        JPanel l3 = new JPanel(new BorderLayout());
        l3.setOpaque(false);
        l3.add(stepperWrap, BorderLayout.WEST);
        l3.add(cu);
        l3.add(quitar, BorderLayout.EAST);
        l3.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        f.add(izq(l3));
        return f;
    }

    private void cambioEnPedido() {
        actualizarPedido();
        construirCatalogo();
    }

    private void actualizarPedido() {
        lineasPanel.removeAll();
        List<LineaPedido> ls = actual.getLineas();
        if (ls.isEmpty()) {
            JLabel vacio = texto("<html><body style='width:240px'>Aún no hay artículos. Toca un artículo del catálogo para añadirlo.</body></html>",
                    12, GRIS, false);
            vacio.setBorder(BorderFactory.createEmptyBorder(18, 0, 0, 0));
            lineasPanel.add(izq(vacio));
        }
        int unidades = 0;
        for (int i = 0; i < ls.size(); i++) {
            lineasPanel.add(izq(filaLinea(i, ls.get(i))));
            unidades += ls.get(i).getCantidad();
        }
        lineasPanel.add(Box.createVerticalGlue());
        lineasPanel.revalidate();
        lineasPanel.repaint();

        articulos.setText(unidades + (unidades == 1 ? " artículo" : " artículos"));
        double total = actual.getTotal(), subtotal = total / (1 + Factura.IVA);
        lblSubtotal.setText(Ui.money(subtotal));
        lblIva.setText(Ui.money(total - subtotal));
        lblTotal.setText(Ui.money(total));
        btnEnviar.setEnabled(!ls.isEmpty());
    }

    private void nuevo() {
        actual = new Pedido(usuario.getNombre(), sucursal == null ? "Sin sucursal" : sucursal);
        creado = LocalDateTime.now();
        enLocal = true;
        detalle.setText("");
        detalle.setPista("Mesa (opcional)");
        notas.setText("");
        datosPedido.setText(usuario.getNombre() + " · " + (sucursal == null ? "Todas las sucursales" : sucursal)
                + " · " + creado.format(HORA));
        actualizarSegmentos();
        actualizarPedido();
        construirCatalogo();
    }

    private void agregar(ItemMenu it) {
        if (!it.isDisponible()) return;
        try { actual.agregarLinea(it, 1); }
        catch (FideException e) { Ui.error(this, e); }
        cambioEnPedido();
    }

    private void mostrarAviso(String mensaje) {
        subtituloPos.setText(mensaje);
        subtituloPos.setForeground(VERDE);
        javax.swing.Timer t = new javax.swing.Timer(4000, e -> {
            subtituloPos.setText(SUBTITULO);
            subtituloPos.setForeground(GRIS);
        });
        t.setRepeats(false);
        t.start();
    }

    private void enviar() {
        String dato = detalle.getText().trim();
        actual.setCliente(enLocal ? "" : dato);
        actual.setTipo(enLocal ? "En local" + (dato.isEmpty() ? "" : " · Mesa " + dato) : "Para llevar");
        actual.setNotas(notas.getText());
        try {
            RepositorioRemoto.get().enviarACocina(actual);
            int numero = actual.getNumero();
            nuevo();
            mostrarAviso(String.format("✔  Pedido #%04d enviado a cocina.", numero));
            cargarPedidos();
        } catch (FideException e) { Ui.error(this, e); }
    }

    @Override public void refrescar() {
        catalogo = RepositorioRemoto.get().items();
        construirChips();
        construirCatalogo();
        cargarPedidos();
    }

    private JPanel vistaPedidos() {
        JPanel p = new JPanel(new BorderLayout(0, 14));
        p.setBackground(CREMA);
        p.setBorder(BorderFactory.createEmptyBorder(24, 28, 24, 28));

        JPanel enc = new JPanel();
        enc.setOpaque(false);
        enc.setLayout(new BoxLayout(enc, BoxLayout.Y_AXIS));
        enc.add(izq(texto("OPERACIÓN", 10, ROJO, true)));
        enc.add(Box.createVerticalStrut(4));
        enc.add(izq(texto("Pedidos y facturas", 30, TEXTO, true)));
        enc.add(Box.createVerticalStrut(4));
        enc.add(izq(texto("Sigue el estado de los pedidos, factura los que están listos o cancela los pendientes.", 13, GRIS, false)));
        p.add(enc, BorderLayout.NORTH);

        tPedidos.setRowHeight(34);
        tPedidos.setFont(new Font(FUENTE, Font.PLAIN, 13));
        tPedidos.getTableHeader().setFont(new Font(FUENTE, Font.BOLD, 12));
        tPedidos.setShowVerticalLines(false);
        tPedidos.setGridColor(BORDE);
        tPedidos.setSelectionBackground(ROJO_SUAVE);
        tPedidos.setSelectionForeground(TEXTO);
        JScrollPane sp = new JScrollPane(tPedidos);
        sp.setBorder(new BordeRedondo(BORDE, 12));
        sp.getViewport().setBackground(Color.WHITE);
        p.add(sp);

        JButton facturar = new Boton("Cobrar pedido LISTO", 0);
        facturar.addActionListener(e -> facturar());
        JButton ver = new Boton("Ver factura", 1);
        ver.addActionListener(e -> verFactura());
        JButton cancelar = new Boton("Cancelar pedido pendiente", 2);
        cancelar.addActionListener(e -> cancelarPedido());
        JPanel b = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        b.setOpaque(false);
        b.add(facturar);
        b.add(ver);
        b.add(cancelar);
        p.add(b, BorderLayout.SOUTH);
        return p;
    }

    private void cargarPedidos() {
        int sel = -1;
        int r0 = tPedidos.getSelectedRow();
        if (r0 >= 0 && r0 < visibles.size()) sel = visibles.get(r0).getNumero();
        visibles = new ArrayList<>();
        for (Pedido p : RepositorioRemoto.get().pedidos())
            if (sucursal == null || sucursal.equals(p.getSucursal())) visibles.add(p);
        mPedidos.setRowCount(0);
        for (Pedido p : visibles)
            mPedidos.addRow(new Object[]{p.getNumero(), p.getFechaHora().format(HORA), p.getCliente(), p.getTipo(),
                    Ui.money(p.getTotal()), p.getEstado()});
        for (int i = 0; i < visibles.size(); i++)
            if (visibles.get(i).getNumero() == sel) tPedidos.setRowSelectionInterval(i, i);
    }

    private void cancelarPedido() {
        int r = tPedidos.getSelectedRow();
        if (r < 0 || r >= visibles.size()) { JOptionPane.showMessageDialog(this, "Seleccione un pedido."); return; }
        Pedido p = visibles.get(r);
        int ok = JOptionPane.showConfirmDialog(this, "¿Cancelar el pedido #" + p.getNumero() + "?",
                "Cancelar pedido", JOptionPane.YES_NO_OPTION);
        if (ok != JOptionPane.YES_OPTION) return;
        try { RepositorioRemoto.get().cancelarPedido(p); }
        catch (FideException e) { Ui.error(this, e); }
        cargarPedidos();
    }

    private void facturar() {
        int r = tPedidos.getSelectedRow();
        if (r < 0 || r >= visibles.size()) { JOptionPane.showMessageDialog(this, "Seleccione un pedido."); return; }
        Pedido p = visibles.get(r);
        try {
            if (p.getEstado() != EstadoPedido.LISTO) throw new FideException("El pedido aún no está LISTO.");
            facturaPanel.mostrar(p, null);
            mostrarVista("factura");
        } catch (FideException e) { Ui.error(this, e); }
    }

    private void verFactura() {
        int r = tPedidos.getSelectedRow();
        if (r < 0 || r >= visibles.size()) { JOptionPane.showMessageDialog(this, "Seleccione un pedido."); return; }
        Pedido p = visibles.get(r);
        for (Factura f : RepositorioRemoto.get().facturas())
            if (f.getPedido().getNumero() == p.getNumero()) {
                facturaPanel.mostrar(p, f);
                mostrarVista("factura");
                return;
            }
        JOptionPane.showMessageDialog(this, "Ese pedido todavía no tiene factura.");
    }
}