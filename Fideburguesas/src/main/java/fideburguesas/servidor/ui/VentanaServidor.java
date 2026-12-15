package fideburguesas.servidor.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.RowFilter;
import javax.swing.SwingUtilities;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableRowSorter;

import fideburguesas.servidor.Bitacora;
import fideburguesas.servidor.Bitacora.Evento;
import fideburguesas.servidor.Bitacora.Tipo;
import fideburguesas.servidor.datos.BaseDatos;
import fideburguesas.servidor.red.ServidorTcp;
import fideburguesas.servidor.servicio.Repositorio;

public class VentanaServidor extends JFrame {
    private static final Color CREMA = new Color(0xF5F2ED), TEXTO = new Color(0x2B2420), GRIS = new Color(0x8A7F76),
            BORDE = new Color(0xE9DFD3), ROJO = new Color(0xB9442F), VERDE = new Color(0x2E7D4F);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final Map<Tipo, Color> COLORES = new EnumMap<>(Tipo.class);
    static {
        COLORES.put(Tipo.SERVIDOR, new Color(0x6B6259));
        COLORES.put(Tipo.RED, new Color(0x2563A8));
        COLORES.put(Tipo.SESION, new Color(0x2E7D4F));
        COLORES.put(Tipo.ACCION, new Color(0xB9442F));
        COLORES.put(Tipo.BD, new Color(0x7B3FA0));
        COLORES.put(Tipo.LECTURA, new Color(0x9A9088));
    }
    private static final String FUENTE = "Segoe UI";

    private final ServidorTcp tcp;
    private final Modelo modelo = new Modelo();
    private final JTable tabla = new JTable(modelo);
    private final TableRowSorter<Modelo> filtro = new TableRowSorter<>(modelo);
    private final Set<Tipo> visibles = EnumSet.complementOf(EnumSet.of(Tipo.LECTURA));
    private final JTextArea detalle = new JTextArea(4, 60);
    private final JCheckBox seguir = new JCheckBox("Seguir el último evento", true);
    private final DefaultListModel<String> clientes = new DefaultListModel<>();
    private final JLabel lblClientes = new JLabel("Clientes conectados: 0");
    private final JLabel lblEventos = new JLabel();

    public VentanaServidor(ServidorTcp tcp) {
        super("FideBurguesas · Servidor");
        this.tcp = tcp;
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(1320, 740);
        setLocationRelativeTo(null);
        getContentPane().setBackground(CREMA);
        setLayout(new BorderLayout(0, 0));
        add(encabezado(), BorderLayout.NORTH);
        add(cuerpo());
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { confirmarSalida(); }
        });
        javax.swing.Timer t = new javax.swing.Timer(1000, e -> actualizarClientes());
        t.start();
        Bitacora.consola(false); // con ventana, el registro se ve aquí
        Bitacora.agregarOyente(ev -> SwingUtilities.invokeLater(() -> agregar(ev)));
    }

    private static JLabel etiqueta(String t, int tam, Color c, boolean negrita) {
        JLabel l = new JLabel(t);
        l.setFont(new Font(FUENTE, negrita ? Font.BOLD : Font.PLAIN, tam));
        l.setForeground(c);
        return l;
    }

    private JComponent encabezado() {
        JPanel p = new JPanel(new BorderLayout(16, 0));
        p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, BORDE),
                BorderFactory.createEmptyBorder(12, 20, 12, 20)));
        JPanel izq = new JPanel();
        izq.setOpaque(false);
        izq.setLayout(new BoxLayout(izq, BoxLayout.Y_AXIS));
        JPanel fila = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        fila.setOpaque(false);
        fila.add(etiqueta("SERVIDOR", 12, ROJO, true));
        fila.add(etiqueta("FideBurguesas", 18, TEXTO, true));
        fila.add(etiqueta("●  En ejecución", 12, VERDE, true));
        izq.add(fila);
        JLabel info = etiqueta("Puerto " + tcp.getPuerto() + "   ·   IP local " + tcp.direccionLocal()
                + "   ·   Base de datos: " + BaseDatos.carpeta(), 12, GRIS, false);
        info.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
        izq.add(info);
        p.add(izq);
        JButton detener = new JButton("Detener servidor");
        detener.setFocusPainted(false);
        detener.setForeground(ROJO);
        detener.setFont(new Font(FUENTE, Font.BOLD, 12));
        detener.addActionListener(e -> confirmarSalida());
        p.add(detener, BorderLayout.EAST);
        return p;
    }

    private JComponent cuerpo() {
        JPanel centro = new JPanel(new BorderLayout(0, 8));
        centro.setOpaque(false);
        centro.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 8));
        centro.add(barraFiltros(), BorderLayout.NORTH);

        tabla.setRowSorter(filtro);
        filtro.setRowFilter(new RowFilter<>() {
            @Override public boolean include(Entry<? extends Modelo, ? extends Integer> e) {
                return visibles.contains(modelo.get(e.getIdentifier()).tipo());
            }
        });
        filtro.setSortable(0, false); filtro.setSortable(1, false); filtro.setSortable(2, false); filtro.setSortable(3, false);
        tabla.setRowHeight(24);
        tabla.setFont(new Font(FUENTE, Font.PLAIN, 12));
        tabla.setShowVerticalLines(false);
        tabla.setGridColor(new Color(0xF0EAE0));
        tabla.setFillsViewportHeight(true);
        tabla.getTableHeader().setFont(new Font(FUENTE, Font.BOLD, 12));
        tabla.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        int[] fijos = {82, 118};
        for (int i = 0; i < fijos.length; i++) {
            tabla.getColumnModel().getColumn(i).setMinWidth(fijos[i]);
            tabla.getColumnModel().getColumn(i).setMaxWidth(fijos[i]);
        }
        tabla.getColumnModel().getColumn(2).setPreferredWidth(250);
        tabla.getColumnModel().getColumn(3).setPreferredWidth(700);
        tabla.setDefaultRenderer(Object.class, new Pintor());
        tabla.getSelectionModel().addListSelectionListener(e -> mostrarDetalle());

        JScrollPane sp = new JScrollPane(tabla);
        sp.setBorder(BorderFactory.createLineBorder(BORDE));
        detalle.setEditable(false);
        detalle.setLineWrap(true);
        detalle.setWrapStyleWord(true);
        detalle.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        detalle.setText("Selecciona un evento para ver su texto completo.");
        JScrollPane spDetalle = new JScrollPane(detalle);
        spDetalle.setBorder(BorderFactory.createLineBorder(BORDE));
        JSplitPane division = new JSplitPane(JSplitPane.VERTICAL_SPLIT, sp, spDetalle);
        division.setResizeWeight(0.82);
        division.setBorder(null);
        centro.add(division);

        JPanel derecha = new JPanel(new BorderLayout(0, 8));
        derecha.setOpaque(false);
        derecha.setBorder(BorderFactory.createEmptyBorder(12, 8, 12, 16));
        derecha.setPreferredSize(new Dimension(290, 100));
        lblClientes.setFont(new Font(FUENTE, Font.BOLD, 13));
        lblClientes.setForeground(TEXTO);
        derecha.add(lblClientes, BorderLayout.NORTH);
        JList<String> lista = new JList<>(clientes);
        lista.setFont(new Font(FUENTE, Font.PLAIN, 12));
        JScrollPane spLista = new JScrollPane(lista);
        spLista.setBorder(BorderFactory.createLineBorder(BORDE));
        derecha.add(spLista);
        JTextArea ayuda = new JTextArea("Origen del registro:\n• Con sesión: usuario (rol) · IP:puerto del cliente.\n"
                + "• Sin sesión: solo IP:puerto.\n\nLas lecturas (consultas que la pantalla repite cada 2 segundos) están ocultas; "
                + "actívalas con el filtro \"Lecturas\".");
        ayuda.setEditable(false);
        ayuda.setOpaque(false);
        ayuda.setLineWrap(true);
        ayuda.setWrapStyleWord(true);
        ayuda.setFont(new Font(FUENTE, Font.PLAIN, 11));
        ayuda.setForeground(GRIS);
        derecha.add(ayuda, BorderLayout.SOUTH);

        JPanel todo = new JPanel(new BorderLayout());
        todo.setOpaque(false);
        todo.add(centro);
        todo.add(derecha, BorderLayout.EAST);
        return todo;
    }

    private JComponent barraFiltros() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        p.setOpaque(false);
        p.add(etiqueta("Mostrar:", 12, GRIS, true));
        for (Tipo t : Tipo.values()) {
            JCheckBox c = new JCheckBox(t.etiqueta, visibles.contains(t));
            c.setOpaque(false);
            c.setFont(new Font(FUENTE, Font.BOLD, 12));
            c.setForeground(COLORES.get(t));
            c.addActionListener(e -> {
                if (c.isSelected()) visibles.add(t); else visibles.remove(t);
                filtro.sort();
                ultimaFila();
            });
            p.add(c);
        }
        seguir.setOpaque(false);
        seguir.setFont(new Font(FUENTE, Font.PLAIN, 12));
        p.add(Box.createHorizontalStrut(10));
        p.add(seguir);
        JButton limpiar = new JButton("Limpiar");
        limpiar.setFocusPainted(false);
        limpiar.addActionListener(e -> modelo.limpiar());
        p.add(limpiar);
        JButton guardar = new JButton("Guardar registro…");
        guardar.setFocusPainted(false);
        guardar.addActionListener(e -> guardarRegistro());
        p.add(guardar);
        lblEventos.setFont(new Font(FUENTE, Font.PLAIN, 11));
        lblEventos.setForeground(GRIS);
        p.add(lblEventos);
        return p;
    }

    private void agregar(Evento e) {
        modelo.agregar(e);
        lblEventos.setText(modelo.getRowCount() + " eventos");
        if (seguir.isSelected() && visibles.contains(e.tipo())) ultimaFila();
    }

    private void ultimaFila() {
        if (!seguir.isSelected() || tabla.getRowCount() == 0) return;
        tabla.scrollRectToVisible(tabla.getCellRect(tabla.getRowCount() - 1, 0, true));
    }

    private void mostrarDetalle() {
        int f = tabla.getSelectedRow();
        if (f < 0) return;
        Evento e = modelo.get(tabla.convertRowIndexToModel(f));
        detalle.setText(e.hora().format(HORA) + "  [" + e.tipo().etiqueta + "]  " + e.origen() + "\n\n" + e.detalle());
        detalle.setCaretPosition(0);
    }

    private void actualizarClientes() {
        List<String> actuales = tcp.clientesConectados();
        if (!actuales.equals(java.util.Collections.list(clientes.elements()))) {
            clientes.clear();
            for (String c : actuales) clientes.addElement(c);
        }
        lblClientes.setText("Clientes conectados: " + actuales.size());
    }

    private void guardarRegistro() {
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new java.io.File("registro-servidor.txt"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        StringBuilder sb = new StringBuilder();
        for (Evento e : modelo.todos())
            sb.append(e.hora().format(HORA)).append(" [").append(e.tipo().etiqueta).append("] ")
                    .append(e.origen()).append(" | ").append(e.detalle()).append('\n');
        try {
            Files.writeString(Path.of(fc.getSelectedFile().toURI()), sb.toString());
            JOptionPane.showMessageDialog(this, "Registro guardado en:\n" + fc.getSelectedFile().getAbsolutePath());
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "No se pudo guardar: " + ex.getMessage());
        }
    }

    private void confirmarSalida() {
        int n = tcp.clientesConectados().size();
        String msg = n == 0 ? "¿Detener el servidor?"
                : "Hay " + n + " cliente(s) conectado(s). ¿Detener el servidor de todos modos?";
        if (JOptionPane.showConfirmDialog(this, msg, "Detener servidor", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION)
            return;
        tcp.detener();
        Repositorio.get().cerrar();
        dispose();
        System.exit(0);
    }

    private static class Modelo extends AbstractTableModel {
        private static final int MAXIMO = 5000;
        private final List<Evento> eventos = new ArrayList<>();
        private final String[] columnas = {"Hora", "Tipo", "Origen", "Detalle"};

        Evento get(int i) { return eventos.get(i); }
        List<Evento> todos() { return new ArrayList<>(eventos); }
        void agregar(Evento e) {
            eventos.add(e);
            fireTableRowsInserted(eventos.size() - 1, eventos.size() - 1);
            if (eventos.size() > MAXIMO) { eventos.remove(0); fireTableRowsDeleted(0, 0); }
        }
        void limpiar() { int n = eventos.size(); eventos.clear(); if (n > 0) fireTableRowsDeleted(0, n - 1); }
        @Override public int getRowCount() { return eventos.size(); }
        @Override public int getColumnCount() { return 4; }
        @Override public String getColumnName(int c) { return columnas[c]; }
        @Override public Object getValueAt(int f, int c) {
            Evento e = eventos.get(f);
            return switch (c) {
                case 0 -> e.hora().format(HORA);
                case 1 -> e.tipo().etiqueta;
                case 2 -> e.origen();
                default -> e.detalle();
            };
        }
    }

    private class Pintor extends DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foco, int fila, int col) {
            super.getTableCellRendererComponent(t, v, sel, foco, fila, col);
            Evento e = modelo.get(t.convertRowIndexToModel(fila));
            setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
            if (col == 3) setText(String.valueOf(v).split("\\R", 2)[0]); // en la tabla solo la primera línea
            setToolTipText("<html><body style='width:480px'>" + String.valueOf(e.detalle()).replace("&", "&amp;").replace("<", "&lt;") + "</body></html>");
            if (!sel) setBackground(fila % 2 == 0 ? Color.WHITE : new Color(0xFBF9F6));
            Color c = COLORES.get(e.tipo());
            setForeground(sel ? t.getSelectionForeground() : col == 1 ? c : col == 3 ? TEXTO : GRIS);
            setFont(new Font(col == 3 ? Font.MONOSPACED : FUENTE, col == 1 ? Font.BOLD : Font.PLAIN, 12));
            return this;
        }
    }
}