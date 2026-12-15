package fideburguesas.cliente.ui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.HeadlessException;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.print.Printable;
import java.awt.print.PrinterException;
import java.awt.print.PrinterJob;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.ScrollPaneConstants;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import fideburguesas.cliente.util.GeneradorFactura;
import fideburguesas.comun.FideException;
import fideburguesas.comun.Ticket;
import fideburguesas.comun.modelo.Factura;
import fideburguesas.comun.modelo.LineaPedido;
import fideburguesas.comun.modelo.Pedido;
import fideburguesas.cliente.red.RepositorioRemoto;

public class FacturaPanel extends Estilo {
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final String[] METODOS = {"Efectivo", "Tarjeta", "Transferencia"};

    private final Runnable alVolver;
    private Pedido pedido;
    private Factura factura;
    private String metodo = "Efectivo";

    private final JLabel titulo = texto("", 28, TEXTO, true);
    private final JLabel subtitulo = texto("", 13, GRIS, false);
    private final Tarjeta insignia = new Tarjeta(VERDE_SUAVE, null, 20);
    private final JLabel txtInsignia = texto("", 11, VERDE, true);
    private final Tarjeta banner = new Tarjeta(VERDE_SUAVE, new Color(0xBFE0CB), 12);
    private final JLabel txtBanner = texto("", 13, VERDE, true);

    private final CajaPanel.CampoConPista nombre = new CajaPanel.CampoConPista("Nombre del cliente");
    private final CajaPanel.CampoConPista correo = new CajaPanel.CampoConPista("Sin registrar");
    private final CajaPanel.CampoConPista recibido = new CajaPanel.CampoConPista("Monto recibido");
    private final JPanel desglose = new JPanel();
    private final JPanel filaMetodos = new JPanel(new GridLayout(1, 3, 10, 0));
    private final JPanel bloqueEfectivo = new JPanel();    
    private final JLabel lblCambio = texto("", 20, VERDE, true);
    private final JLabel aviso = texto(" ", 12, ROJO, false);
    private final JButton accion = new Boton("", 0);
    private final JPanel papel = new JPanel();
    private final JLabel tituloRecibo = texto("", 14, TEXTO, true);
    private final JButton btnPdf = new Boton("⬇  Descargar PDF", 1);
    private final JButton btnImprimir = new Boton("🖨  Reimprimir", 1);
    private final JLabel nota = texto("", 11, GRIS, false);

    public FacturaPanel(Runnable alVolver, Runnable alNuevo) {
        this.alVolver = alVolver;        
        setLayout(new BorderLayout(20, 0));
        setBackground(CREMA);
        setBorder(BorderFactory.createEmptyBorder(18, 28, 18, 28));
        add(columnaIzquierda());
        add(columnaDerecha(), BorderLayout.EAST);

        DocumentListener d = new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { actualizar(); }
            @Override public void removeUpdate(DocumentEvent e) { actualizar(); }
            @Override public void changedUpdate(DocumentEvent e) { actualizar(); }
        };
        nombre.getDocument().addDocumentListener(d);
        correo.getDocument().addDocumentListener(d);
        recibido.getDocument().addDocumentListener(d);
        accion.addActionListener(e -> { if (factura == null) cobrar(); else alNuevo.run(); });
        btnPdf.addActionListener(e -> descargar());
        btnImprimir.addActionListener(e -> imprimir());
    }

    private JComponent columnaIzquierda() {
        JPanel col = new JPanel();
        col.setOpaque(false);
        col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));

        JButton volver = new JButton("← Punto de venta");
        volver.setBorderPainted(false);
        volver.setContentAreaFilled(false);
        volver.setFocusPainted(false);
        volver.setMargin(new Insets(0, 0, 0, 0));
        volver.setFont(new Font(FUENTE, Font.BOLD, 12));
        volver.setForeground(ROJO);
        volver.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        volver.addActionListener(e -> alVolver.run());
        JPanel migas = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        migas.setOpaque(false);
        migas.add(volver);
        migas.add(texto("/  Facturas", 12, GRIS, false));
        col.add(izq(migas));
        col.add(Box.createVerticalStrut(10));

        insignia.setLayout(new BorderLayout());
        insignia.setBorder(BorderFactory.createEmptyBorder(4, 14, 4, 14));
        insignia.add(txtInsignia);
        JPanel cab = new JPanel(new BorderLayout());
        cab.setOpaque(false);
        JPanel t = new JPanel();
        t.setOpaque(false);
        t.setLayout(new BoxLayout(t, BoxLayout.Y_AXIS));
        t.add(izq(titulo));
        t.add(Box.createVerticalStrut(4));
        t.add(izq(subtitulo));
        cab.add(t);
        JPanel ins = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 6));
        ins.setOpaque(false);
        ins.add(insignia);
        cab.add(ins, BorderLayout.EAST);
        col.add(izq(cab));
        col.add(Box.createVerticalStrut(12));

        banner.setLayout(new BorderLayout());
        banner.setBorder(BorderFactory.createEmptyBorder(11, 16, 11, 16));
        banner.add(txtBanner);
        col.add(izq(banner));
        col.add(Box.createVerticalStrut(12));

        col.add(izq(tarjetaClientes()));
        col.add(Box.createVerticalStrut(12));
        col.add(izq(tarjetaDesglose()));
        col.add(Box.createVerticalStrut(12));
        col.add(izq(tarjetaPago()));
        col.add(Box.createVerticalGlue());

        JScrollPane sp = new JScrollPane(envolver(col), ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sp.setBorder(null);
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        CajaPanel.fino(sp);
        return sp;
    }

    private static JPanel envolver(JPanel col) {
        class Fondo extends JPanel implements Scrollable {
            Fondo() { super(new BorderLayout()); setOpaque(false); }
            @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
            @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 16; }
            @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return 80; }
            @Override public boolean getScrollableTracksViewportWidth() { return true; }
            @Override public boolean getScrollableTracksViewportHeight() { return false; }
        }
        Fondo f = new Fondo();
        f.add(col, BorderLayout.NORTH);
        return f;
    }

    private static Tarjeta tarjeta() {
        Tarjeta t = new Tarjeta(Color.WHITE, BORDE, 14);
        t.setLayout(new BoxLayout(t, BoxLayout.Y_AXIS));
        t.setBorder(BorderFactory.createEmptyBorder(16, 20, 18, 20));
        return t;
    }

    private static Tarjeta cuadro(JComponent campo) {
        Tarjeta c = new Tarjeta(Color.WHITE, BORDE_CAMPO, 10);
        c.setLayout(new BorderLayout());
        c.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
        c.add(campo);
        c.setPreferredSize(new Dimension(200, 40));
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        return c;
    }

    private JPanel campoEtiquetado(String etiqueta, JComponent campo) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.add(izq(texto(etiqueta, 12, GRIS, true)));
        p.add(Box.createVerticalStrut(5));
        p.add(izq(cuadro(campo)));
        return p;
    }

    private JPanel tarjetaClientes() {
        Tarjeta t = tarjeta();
        JPanel cab = new JPanel(new BorderLayout());
        cab.setOpaque(false);
        cab.add(texto("Datos del cliente", 15, TEXTO, true));
        cab.add(texto("Opcionales", 11, GRIS, false), BorderLayout.EAST);
        t.add(izq(cab));
        t.add(Box.createVerticalStrut(12));
        JPanel fila = new JPanel(new GridLayout(1, 2, 14, 0));
        fila.setOpaque(false);
        fila.add(campoEtiquetado("Nombre", nombre));
        fila.add(campoEtiquetado("Correo electrónico", correo));
        t.add(izq(fila));
        return t;
    }

    private JPanel tarjetaDesglose() {
        Tarjeta t = tarjeta();
        t.add(izq(texto("Desglose del pedido", 15, TEXTO, true)));
        t.add(Box.createVerticalStrut(10));
        desglose.setOpaque(false);
        desglose.setLayout(new GridBagLayout());
        t.add(izq(desglose));
        return t;
    }

    private JPanel tarjetaPago() {
        Tarjeta t = tarjeta();
        t.add(izq(texto("Método de pago", 15, TEXTO, true)));
        t.add(Box.createVerticalStrut(10));
        filaMetodos.setOpaque(false);
        t.add(izq(filaMetodos));
        t.add(Box.createVerticalStrut(12));

        bloqueEfectivo.setOpaque(false);
        bloqueEfectivo.setLayout(new GridLayout(1, 2, 14, 0));
        bloqueEfectivo.add(campoEtiquetado("Efectivo recibido", recibido));
        Tarjeta cambio = new Tarjeta(VERDE_SUAVE, null, 10);
        cambio.setLayout(new BorderLayout());
        cambio.setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 14));
        cambio.add(lblCambio);
        cambio.setPreferredSize(new Dimension(200, 40));
        JPanel cp = new JPanel();
        cp.setOpaque(false);
        cp.setLayout(new BoxLayout(cp, BoxLayout.Y_AXIS));
        cp.add(izq(texto("Cambio a entregar", 12, GRIS, true)));
        cp.add(Box.createVerticalStrut(5));
        cambio.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        cp.add(izq(cambio));
        bloqueEfectivo.add(cp);
        t.add(izq(bloqueEfectivo));
        t.add(Box.createVerticalStrut(6));
        t.add(izq(aviso));
        t.add(Box.createVerticalStrut(8));
        JPanel b = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        b.setOpaque(false);
        b.add(accion);
        t.add(izq(b));
        return t;
    }

    private JComponent columnaDerecha() {
        Tarjeta t = new Tarjeta(Color.WHITE, BORDE, 14);
        t.setLayout(new BorderLayout(0, 12));
        t.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
        JPanel cab = new JPanel();
        cab.setOpaque(false);
        cab.setLayout(new BoxLayout(cab, BoxLayout.Y_AXIS));
        cab.add(izq(tituloRecibo));
        cab.add(Box.createVerticalStrut(2));
        cab.add(izq(texto("Vista imprimible", 11, GRIS, false)));
        t.add(cab, BorderLayout.NORTH);

        papel.setLayout(new BoxLayout(papel, BoxLayout.Y_AXIS));
        papel.setBackground(Color.WHITE);
        papel.setBorder(BorderFactory.createCompoundBorder(new BordeRedondo(BORDE_CAMPO, 8),
                BorderFactory.createEmptyBorder(14, 14, 14, 14)));
        JScrollPane sp = new JScrollPane(papel);
        sp.setBorder(null);
        sp.getViewport().setBackground(Color.WHITE);
        CajaPanel.fino(sp);
        t.add(sp);

        JPanel sur = new JPanel();
        sur.setOpaque(false);
        sur.setLayout(new BoxLayout(sur, BoxLayout.Y_AXIS));
        JPanel bs = new JPanel(new GridLayout(1, 2, 8, 0));
        bs.setOpaque(false);
        bs.add(btnPdf);
        bs.add(btnImprimir);
        sur.add(izq(bs));
        sur.add(Box.createVerticalStrut(8));
        sur.add(izq(nota));
        t.add(sur, BorderLayout.SOUTH);
        t.setPreferredSize(new Dimension(390, 100));
        return t;
    }
    
    public void mostrar(Pedido p, Factura f) {
        pedido = p;
        factura = f;
        metodo = f != null ? f.getMetodoPago() : "Efectivo";
        String cliente = p.getCliente();
        nombre.setText(f != null || "Cliente general".equals(cliente) ? ("Cliente general".equals(cliente) ? "" : cliente) : cliente);
        correo.setText(p.getCorreo());
        recibido.setText(f != null && "Efectivo".equals(f.getMetodoPago()) ? String.format("%.0f", f.getRecibido()) : "");
        reconstruir();
    }

    private String numeroFactura() {
        return Ticket.numero(factura != null ? factura.getNumero() : RepositorioRemoto.get().facturas().size() + 1);
    }

    private void reconstruir() {
        boolean emitida = factura != null;
        titulo.setText(emitida ? "Factura emitida" : "Cobrar pedido");
        subtitulo.setText(String.format("Pedido #%04d · Factura %s · %s · Sucursal %s", pedido.getNumero(),
                emitida ? numeroFactura() : "por emitir", pedido.getTipo(), pedido.getSucursal()));
        txtInsignia.setText(emitida ? "Facturado" : "Por cobrar");
        txtInsignia.setForeground(emitida ? VERDE : new Color(0x8A5A12));
        insignia.setFondo(emitida ? VERDE_SUAVE : new Color(0xFBEFD2));
        banner.setVisible(emitida);
        if (emitida) {
            String pago = factura.getMetodoPago() + " " + Ui.money(factura.getRecibido());
            if ("Efectivo".equals(factura.getMetodoPago())) pago += " · Vuelto " + Ui.money(factura.getVuelto());
            txtBanner.setText("✔  Factura emitida — Factura " + numeroFactura() + " · " + pago + " · "
                    + pedido.getCajero() + " · " + factura.getFecha().format(HORA));
        }
        nombre.setEnabled(!emitida);
        correo.setEnabled(!emitida);
        recibido.setEnabled(!emitida);
        accion.setText(emitida ? "+  Nuevo pedido" : "Cobrar y facturar");
        btnPdf.setEnabled(emitida);
        btnImprimir.setEnabled(emitida);
        nota.setText("<html><body style='width:320px'>" + (emitida ? "Pedido ya facturado: solo descarga o reimprime la misma factura."
                : "La factura se emite al confirmar el cobro.") + "</body></html>");
        construirDesglose();
        construirMetodos();
        actualizar();
    }

    private void construirDesglose() {
        desglose.removeAll();
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = 0;
        c.insets = new Insets(5, 0, 5, 0);
        c.fill = GridBagConstraints.HORIZONTAL;
        String[] cab = {"Producto", "Cant.", "P. unitario", "Importe"};
        for (int i = 0; i < 4; i++) {
            c.gridx = i;
            c.weightx = i == 0 ? 1 : 0;
            JLabel l = texto(cab[i], 11, GRIS, true);
            if (i > 0) l.setHorizontalAlignment(SwingConstants.RIGHT);
            l.setPreferredSize(new Dimension(i == 0 ? 160 : 90, 18));
            desglose.add(l, c);
        }
        for (LineaPedido l : pedido.getLineas()) {
            c.gridy++;
            fila(c, l.getItem().getNombre(), String.valueOf(l.getCantidad()),
                    Ui.money(l.getSubtotal() / l.getCantidad()), Ui.money(l.getSubtotal()), false);
        }
        double total = pedido.getTotal(), sub = total / (1 + Factura.IVA);
        c.gridy++;
        c.gridx = 0;
        c.gridwidth = 4;
        desglose.add(Box.createVerticalStrut(4), c);
        c.gridwidth = 1;
        c.gridy++;
        fila(c, "Subtotal", "", "", Ui.money(sub), false);
        c.gridy++;
        fila(c, "Impuesto (IVA 13% incluido)", "", "", Ui.money(total - sub), false);
        c.gridy++;
        fila(c, "Total", "", "", Ui.money(total), true);
        desglose.revalidate();
        desglose.repaint();
    }

    private void fila(GridBagConstraints c, String a, String b, String d, String e, boolean fuerte) {
        String[] v = {a, b, d, e};
        for (int i = 0; i < 4; i++) {
            c.gridx = i;
            c.weightx = i == 0 ? 1 : 0;
            JLabel l = texto(v[i], fuerte ? 15 : 13, TEXTO, fuerte || i == 3);
            if (i > 0) l.setHorizontalAlignment(SwingConstants.RIGHT);
            l.setPreferredSize(new Dimension(i == 0 ? 160 : 90, 20));
            desglose.add(l, c);
        }
    }

    private void construirMetodos() {
        filaMetodos.removeAll();
        for (String m : METODOS) {
            Seg b = new Seg(m, m.equals(metodo), factura != null && m.equals(metodo));
            if (factura == null) b.addActionListener(e -> { metodo = m; construirMetodos(); actualizar(); });
            else b.setCursor(Cursor.getDefaultCursor());
            filaMetodos.add(b);
        }
        filaMetodos.revalidate();
        filaMetodos.repaint();
    }

    private double leerRecibido() {
        String s = recibido.getText().replaceAll("[^0-9.]", "");
        if (s.isEmpty()) return 0;
        try { return Double.parseDouble(s); } catch (NumberFormatException e) { return 0; }
    }

    private void actualizar() {
        if (pedido == null) return;
        boolean efectivo = "Efectivo".equals(metodo);
        bloqueEfectivo.setVisible(efectivo);
        double total = pedido.getTotal();
        if (factura != null) {
            lblCambio.setText(Ui.money(factura.getVuelto()));
            aviso.setText(" ");
        } else {
            double rec = leerRecibido();
            lblCambio.setText(Ui.money(Math.max(0, rec - total)));
            boolean falta = efectivo && rec < total;
            aviso.setText(falta && rec > 0 ? "Faltan " + Ui.money(total - rec) + " para cubrir el total."
                    : !efectivo ? "Se cobrará " + Ui.money(total) + " con " + metodo.toLowerCase() + "." : " ");
            aviso.setForeground(falta ? ROJO : GRIS);
            accion.setEnabled(!falta);
        }
        if (factura != null) accion.setEnabled(true);
        tituloRecibo.setText("Factura " + numeroFactura());
        construirRecibo();
    }

    private void construirRecibo() {
        papel.removeAll();
        List<List<String>> secciones = factura != null ? Ticket.secciones(factura)
                : Ticket.secciones(pedido, nombre.getText().trim(), correo.getText().trim(), numeroFactura(),
                        LocalDateTime.now(), metodo, "Efectivo".equals(metodo) ? leerRecibido() : pedido.getTotal(), false);
        for (int i = 0; i < secciones.size(); i++) {
            List<String> sec = secciones.get(i);
            boolean estado = sec.get(0).trim().startsWith("ESTADO");
            JTextArea a = new JTextArea(String.join("\n", sec));
            a.setEditable(false);
            a.setFocusable(false);
            a.setFont(new Font(Font.MONOSPACED, estado ? Font.BOLD : Font.PLAIN, 11));
            a.setForeground(TEXTO);
            a.setOpaque(false);
            a.setBorder(BorderFactory.createEmptyBorder(3, 0, 3, 0));
            if (i > 0 && !estado) papel.add(izq(new Raya()));
            if (estado) {
                a.setText(sec.get(0).trim());
                
                Tarjeta caja = new Tarjeta(factura != null ? VERDE_SUAVE : new Color(0xFBEFD2),
                        factura != null ? new Color(0xBFE0CB) : new Color(0xE8CF9A), 6);
                caja.setLayout(new FlowLayout(FlowLayout.CENTER, 0, 4));
                a.setForeground(factura != null ? VERDE : new Color(0x8A5A12));
                caja.add(a);
                caja.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
                papel.add(Box.createVerticalStrut(6));
                papel.add(izq(caja));
                papel.add(Box.createVerticalStrut(6));
            } else papel.add(izq(a));
        }
        papel.revalidate();
        papel.repaint();
    }

    private void cobrar() {
        try {
            pedido.setCliente(nombre.getText());
            pedido.setCorreo(correo.getText());
            double rec = "Efectivo".equals(metodo) ? leerRecibido() : pedido.getTotal();
            Factura f = RepositorioRemoto.get().facturar(pedido, metodo, rec);
            GeneradorFactura.generar(f);
            factura = f;
            reconstruir();
        } catch (FideException e) { Ui.error(this, e); }
    }

    private void descargar() {
        try {
            Path origen = GeneradorFactura.generar(factura);
            JFileChooser fc = new JFileChooser();
            fc.setDialogTitle("Guardar factura en PDF");
            fc.setSelectedFile(new File(Ticket.numero(factura.getNumero()) + ".pdf"));
            if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
            Files.copy(origen, fc.getSelectedFile().toPath(), StandardCopyOption.REPLACE_EXISTING);
            JOptionPane.showMessageDialog(this, "Factura guardada en:\n" + fc.getSelectedFile().getAbsolutePath());
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "No se pudo guardar la factura: " + e.getMessage());
        }
    }

    private void imprimir() {
        List<String> lineas = Ticket.plano(Ticket.secciones(factura));
        Printable contenido = (g, pf, pagina) -> {
            int alto = 12, porPagina = Math.max(1, (int) (pf.getImageableHeight() / alto));
            int ini = pagina * porPagina;
            if (ini >= lineas.size()) return Printable.NO_SUCH_PAGE;
            Graphics2D g2 = (Graphics2D) g;
            g2.translate(pf.getImageableX(), pf.getImageableY());
            g2.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 9));
            g2.setColor(Color.BLACK);
            for (int i = ini; i < Math.min(lineas.size(), ini + porPagina); i++)
                g2.drawString(lineas.get(i), 0, (i - ini + 1) * alto);
            return Printable.PAGE_EXISTS;
        };
        try {
            PrinterJob job = PrinterJob.getPrinterJob();
            job.setJobName(Ticket.numero(factura.getNumero()));
            job.setPrintable(contenido);
            if (job.printDialog()) job.print();
        } catch (PrinterException | HeadlessException e) {
            JOptionPane.showMessageDialog(this, "No se pudo imprimir: " + e.getMessage());
        }
    }

    private static class Raya extends JComponent {
        Raya() { setPreferredSize(new Dimension(10, 9)); setMaximumSize(new Dimension(Integer.MAX_VALUE, 9)); }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setColor(GRIS);
            g2.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{2f, 3f}, 0f));
            g2.drawLine(0, getHeight() / 2, getWidth(), getHeight() / 2);
            g2.dispose();
        }
    }

    private static class Seg extends JButton {
        private final boolean elegido, confirmado;
        Seg(String t, boolean elegido, boolean confirmado) {
            super(t);
            this.elegido = elegido;
            this.confirmado = confirmado;
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setFont(new Font(FUENTE, Font.BOLD, 13));
            setForeground(elegido ? ROJO : TEXTO);
            setBorder(BorderFactory.createEmptyBorder(11, 12, 11, 12));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(elegido ? ROJO_SUAVE : Color.WHITE);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            g2.setColor(elegido ? ROJO : BORDE_CAMPO);
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            g2.dispose();
            super.paintComponent(g);
            if (confirmado) {
                Graphics2D h = (Graphics2D) g.create();
                h.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                h.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                h.setFont(new Font(FUENTE, Font.BOLD, 9));
                String s = "Confirmado";
                int w = h.getFontMetrics().stringWidth(s) + 12;
                h.setColor(VERDE_SUAVE);
                h.fillRoundRect(getWidth() - w - 6, 4, w, 14, 14, 14);
                h.setColor(VERDE);
                h.drawString(s, getWidth() - w, 14);
                h.dispose();
            }
        }
    }
}
