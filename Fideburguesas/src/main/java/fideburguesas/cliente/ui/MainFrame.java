package fideburguesas.cliente.ui;

import fideburguesas.comun.modelo.Administrador;
import fideburguesas.comun.modelo.Usuario;

import java.awt.*;
import javax.swing.*;

public class MainFrame extends JFrame {
    private final CajaPanel caja;
    private final CocinaPanel cocina;

    public MainFrame(Usuario u) {
        super("FideBurguesas POS - " + u.getNombre() + " (" + u.getRol() + ")");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        caja = new CajaPanel(u);
        cocina = new CocinaPanel(u);

        JTabbedPane tabs = new JTabbedPane();
        tabs.add("Caja", caja);
        tabs.add("Cocina", cocina);
        if (u instanceof Administrador) {
            ProductosPanel productos = new ProductosPanel();
            CombosPanel combos = new CombosPanel();
            // El selector "Producto / Combo" del formulario de combos lleva a la pestaña de productos
            combos.setAlElegirProducto(() -> {
                tabs.setSelectedComponent(productos);
                productos.nuevoProducto();
            });
            tabs.add("Cajeros", new CajerosPanel());
            tabs.add("Productos", productos);
            tabs.add("Combos", combos);
            tabs.add("Ventas", new VentasPanel());
        }
        tabs.addChangeListener(e -> {
            Component c = tabs.getSelectedComponent();
            if (c instanceof Refrescable r) r.refrescar();
        });

        JPanel barra = new JPanel(new BorderLayout());
        barra.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
        barra.add(new JLabel("Sesión: " + u.getNombre() + " · " + u.getRol()), BorderLayout.WEST);
        JButton otra = new JButton("＋ Abrir otra caja");
        otra.addActionListener(e -> new LoginFrame().setVisible(true));
        JButton volver = new JButton("← Volver al inicio de sesión");
        volver.addActionListener(e -> cerrarSesion());
        JPanel botones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        botones.add(otra);
        botones.add(volver);
        barra.add(botones, BorderLayout.EAST);

        JPanel raiz = new JPanel(new BorderLayout());
        raiz.add(barra, BorderLayout.NORTH);
        raiz.add(tabs);
        setContentPane(raiz);
        setSize(1200, 820);
        setLocationRelativeTo(null);
        
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosed(java.awt.event.WindowEvent e) {
                caja.detener();
                cocina.detener();
                salirSiNoHayVentanas();
            }
        });
    }

    private void cerrarSesion() {
        new LoginFrame().setVisible(true);
        dispose();
    }

    static void salirSiNoHayVentanas() {
        SwingUtilities.invokeLater(() -> {
            for (Window w : Window.getWindows()) if (w.isVisible()) return;
            System.exit(0);
        });
    }
}