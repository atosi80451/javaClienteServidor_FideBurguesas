package fideburguesas.cliente.ui;

import fideburguesas.comun.modelo.Cajero;
import fideburguesas.comun.modelo.Factura;
import fideburguesas.comun.modelo.Pedido;
import fideburguesas.cliente.red.RepositorioRemoto;

import java.awt.*;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.TreeSet;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public class VentasPanel extends Estilo implements Refrescable {
    private static final String TODAS = "Todas las sucursales";
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final JSpinner desde = selectorFecha(LocalDate.now().minusDays(30));
    private final JSpinner hasta = selectorFecha(LocalDate.now());
    private final JComboBox<String> sucursal = new JComboBox<>(new String[]{TODAS});
    private final JComboBox<String> vista = new JComboBox<>(new String[]{"Pedidos", "Facturas"});
    private final DefaultTableModel mPedidos = Ui.modelo("N°", "Fecha", "Cajero", "Sucursal", "Cliente", "Estado", "Total");
    private final DefaultTableModel mFacturas = Ui.modelo("Factura", "Fecha", "Pedido", "Sucursal", "Cajero", "Pago", "Subtotal", "IVA", "Total");
    private final JTable tabla = new JTable(mPedidos);
    private final JLabel nPedidos = texto("0", 26, TEXTO, true);
    private final JLabel nFacturas = texto("0", 26, TEXTO, true);
    private final JLabel totalFacturado = texto("₡0", 26, TEXTO, true);
    private final JLabel aviso = texto(" ", 12, ROJO, false);
    private boolean cargando;

    public VentasPanel() {
        estilizar(sucursal);
        estilizar(vista);
        tabla.setRowHeight(32);
        tabla.setFont(new Font(FUENTE, Font.PLAIN, 13));
        tabla.getTableHeader().setFont(new Font(FUENTE, Font.BOLD, 12));
        tabla.setShowVerticalLines(false);
        tabla.setGridColor(BORDE);
        tabla.setSelectionBackground(ROJO_SUAVE);
        tabla.setSelectionForeground(TEXTO);

        setLayout(new BorderLayout(0, 14));
        setBackground(CREMA);
        setBorder(BorderFactory.createEmptyBorder(24, 28, 24, 28));

        JPanel arriba = new JPanel();
        arriba.setOpaque(false);
        arriba.setLayout(new BoxLayout(arriba, BoxLayout.Y_AXIS));
        arriba.add(izq(texto("ADMINISTRACIÓN", 10, ROJO, true)));
        arriba.add(Box.createVerticalStrut(4));
        arriba.add(izq(texto("Consultas de ventas", 30, TEXTO, true)));
        arriba.add(Box.createVerticalStrut(4));
        arriba.add(izq(texto("Consulta pedidos y facturas por rango de fechas y sucursal.", 13, GRIS, false)));
        arriba.add(Box.createVerticalStrut(14));
        arriba.add(izq(tarjetaFiltros()));
        arriba.add(Box.createVerticalStrut(4));
        arriba.add(izq(aviso));
        arriba.add(Box.createVerticalStrut(6));
        arriba.add(izq(resumen()));
        add(arriba, BorderLayout.NORTH);

        JScrollPane sp = new JScrollPane(tabla);
        sp.setBorder(new BordeRedondo(BORDE, 12));
        sp.getViewport().setBackground(Color.WHITE);
        add(sp);

        desde.addChangeListener(e -> consultar());
        hasta.addChangeListener(e -> consultar());
        sucursal.addActionListener(e -> consultar());
        vista.addActionListener(e -> consultar());
        refrescar();
    }

    private static JSpinner selectorFecha(LocalDate f) {
        Date d = Date.from(f.atStartOfDay(ZoneId.systemDefault()).toInstant());
        JSpinner s = new JSpinner(new SpinnerDateModel(d, null, null, Calendar.DAY_OF_MONTH));
        s.setEditor(new JSpinner.DateEditor(s, "dd/MM/yyyy"));
        s.setPreferredSize(new Dimension(150, 42));
        return s;
    }

    private static LocalDate aFecha(JSpinner s) {
        return ((Date) s.getValue()).toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }

    private JPanel campo(String etiqueta, JComponent c) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.add(izq(texto(etiqueta, 12, TEXTO, true)));
        p.add(Box.createVerticalStrut(5));
        p.add(izq(c));
        return p;
    }

    private Tarjeta tarjetaFiltros() {
        Tarjeta t = new Tarjeta(Color.WHITE, BORDE, 14);
        t.setLayout(new FlowLayout(FlowLayout.LEFT, 14, 0));
        t.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));
        t.add(campo("Desde", desde));
        t.add(campo("Hasta", hasta));
        t.add(campo("Sucursal", sucursal));
        t.add(campo("Ver", vista));
        JButton actualizar = new Boton("Actualizar", 1);
        actualizar.addActionListener(e -> refrescar());
        JPanel b = new JPanel();
        b.setOpaque(false);
        b.setLayout(new BoxLayout(b, BoxLayout.Y_AXIS));
        b.add(Box.createVerticalStrut(19));
        b.add(actualizar);
        t.add(b);
        t.setMaximumSize(new Dimension(Integer.MAX_VALUE, 100));
        return t;
    }

    private JPanel resumen() {
        JPanel f = new JPanel(new GridLayout(1, 3, 12, 0));
        f.setOpaque(false);
        f.add(tarjetaResumen("Pedidos en el rango", nPedidos));
        f.add(tarjetaResumen("Facturas emitidas", nFacturas));
        f.add(tarjetaResumen("Total facturado", totalFacturado));
        f.setMaximumSize(new Dimension(Integer.MAX_VALUE, 90));
        return f;
    }

    private Tarjeta tarjetaResumen(String etiqueta, JLabel valor) {
        Tarjeta t = new Tarjeta(Color.WHITE, BORDE, 14);
        t.setLayout(new BoxLayout(t, BoxLayout.Y_AXIS));
        t.setBorder(BorderFactory.createEmptyBorder(12, 18, 12, 18));
        t.add(izq(texto(etiqueta, 12, GRIS, false)));
        t.add(Box.createVerticalStrut(2));
        t.add(izq(valor));
        return t;
    }

    private static boolean cumple(LocalDate fecha, String sucPedido, LocalDate d, LocalDate h, String filtro) {
        boolean enRango = !fecha.isBefore(d) && !fecha.isAfter(h);
        boolean enSucursal = filtro == null || TODAS.equals(filtro) || filtro.equals(sucPedido);
        return enRango && enSucursal;
    }

    private void consultar() {
        if (cargando) return;
        mPedidos.setRowCount(0);
        mFacturas.setRowCount(0);
        LocalDate d = aFecha(desde), h = aFecha(hasta);
        String filtro = (String) sucursal.getSelectedItem();
        int np = 0, nf = 0;
        double total = 0;

        if (d.isAfter(h)) {
            aviso.setText("La fecha inicial es posterior a la final.");
        } else {
            aviso.setText(" ");
            List<Pedido> ps = new ArrayList<>(RepositorioRemoto.get().pedidos());
            ps.sort(Comparator.comparingInt(Pedido::getNumero).reversed());
            for (Pedido p : ps) {
                if (!cumple(p.getFechaHora().toLocalDate(), p.getSucursal(), d, h, filtro)) continue;
                mPedidos.addRow(new Object[]{p.getNumero(), p.getFechaHora().format(FECHA), p.getCajero(), p.getSucursal(),
                        p.getCliente(), p.getEstado(), Ui.money(p.getTotal())});
                np++;
            }
            List<Factura> fs = new ArrayList<>(RepositorioRemoto.get().facturas());
            fs.sort(Comparator.comparingInt(Factura::getNumero).reversed());
            for (Factura f : fs) {
                Pedido p = f.getPedido();
                if (!cumple(f.getFecha().toLocalDate(), p.getSucursal(), d, h, filtro)) continue;
                mFacturas.addRow(new Object[]{String.format("%06d", f.getNumero()), f.getFecha().format(FECHA),
                        "#" + p.getNumero(), p.getSucursal(), p.getCajero(), f.getMetodoPago(),
                        Ui.money(f.getSubtotal()), Ui.money(f.getImpuesto()), Ui.money(f.getTotal())});
                nf++;
                total += f.getTotal();
            }
        }
        nPedidos.setText(String.valueOf(np));
        nFacturas.setText(String.valueOf(nf));
        totalFacturado.setText(Ui.money(total));
        tabla.setModel(vista.getSelectedIndex() == 0 ? mPedidos : mFacturas);
    }

    @Override public void refrescar() {
        cargando = true;
        Object seleccion = sucursal.getSelectedItem();
        TreeSet<String> sucs = new TreeSet<>(List.of("Centro", "Heredia", "Alajuela", "Cartago"));
        for (Cajero c : RepositorioRemoto.get().cajeros()) sucs.add(c.getSucursal());
        for (Pedido p : RepositorioRemoto.get().pedidos()) sucs.add(p.getSucursal());
        sucursal.removeAllItems();
        sucursal.addItem(TODAS);
        for (String s : sucs) sucursal.addItem(s);
        if (seleccion != null) sucursal.setSelectedItem(seleccion);
        cargando = false;
        consultar();
    }
}
