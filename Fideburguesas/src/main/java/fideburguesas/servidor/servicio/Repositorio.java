package fideburguesas.servidor.servicio;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;

import fideburguesas.comun.FideException;
import fideburguesas.comun.modelo.Administrador;
import fideburguesas.comun.modelo.Cajero;
import fideburguesas.comun.modelo.Combo;
import fideburguesas.comun.modelo.EstadoPedido;
import fideburguesas.comun.modelo.Factura;
import fideburguesas.comun.modelo.ItemMenu;
import fideburguesas.comun.modelo.Pedido;
import fideburguesas.comun.modelo.Producto;
import fideburguesas.comun.modelo.Usuario;
import fideburguesas.servidor.Bitacora;
import fideburguesas.servidor.datos.BaseDatos;
import fideburguesas.servidor.datos.FacturaDao;
import fideburguesas.servidor.datos.ItemDao;
import fideburguesas.servidor.datos.PedidoDao;
import fideburguesas.servidor.datos.UsuarioDao;

public class Repositorio {
    private static Repositorio instancia;

    public static synchronized Repositorio get() {
        if (instancia == null) instancia = new Repositorio();
        return instancia;
    }

    private interface Accion<T> { T ejecutar() throws SQLException, FideException; }

    private final Connection cn;
    private final UsuarioDao usuarios;
    private final ItemDao items;
    private final PedidoDao pedidos;
    private final FacturaDao facturas;
    private final List<BlockingQueue<Pedido>> monitores = new CopyOnWriteArrayList<>();

    private Repositorio() {
        try {
            cn = BaseDatos.abrir();
        } catch (SQLException e) {
            throw new IllegalStateException("No se pudo abrir la base de datos: " + e.getMessage()
                    + "\n¿Hay otro servidor usando la misma base de datos?", e);
        }
        usuarios = new UsuarioDao(cn);
        items = new ItemDao(cn);
        pedidos = new PedidoDao(cn);
        facturas = new FacturaDao(cn);
        try {
            if (tx(usuarios::contar) == 0) sembrar();
        } catch (FideException e) { throw new IllegalStateException(e.getMessage(), e); }
    }

    private void sembrar() throws FideException {
        tx(() -> {
            usuarios.insertar(new Administrador("admin", "admin123", "Administrador"));
            usuarios.insertar(new Cajero("cajero1", "1234", "1-1111-1111", "Ana Mora", "Diurno", "Heredia"));
            Producto h = new Producto(items.siguienteId(), "Hamburguesa Clásica", "Hamburguesa", 3500);
            items.insertar(h);
            Producto p = new Producto(items.siguienteId(), "Papas Fritas", "Acompañamiento", 1800);
            items.insertar(p);
            Producto r = new Producto(items.siguienteId(), "Refresco", "Bebida", 1200);
            items.insertar(r);
            items.insertar(new Combo(items.siguienteId(), "Combo Clásico", List.of(h, p, r), 10));
            return null;
        });
    }

    private <T> T tx(Accion<T> accion) throws FideException {
        try {
            T r = accion.ejecutar();
            cn.commit();
            return r;
        } catch (FideException e) {
            deshacer();
            throw e;
        } catch (SQLException e) {
            deshacer();
            throw new FideException("Error de base de datos: " + e.getMessage(), e);
        }
    }

    private <T> T txSinAviso(Accion<T> accion) {
        try { return tx(accion); }
        catch (FideException e) { throw new IllegalStateException(e.getMessage(), e); }
    }

    private void deshacer() {
        try { cn.rollback(); } catch (SQLException ignorado) { }
    }

    private Map<Integer, ItemMenu> catalogo() throws SQLException, FideException {
        Map<Integer, ItemMenu> m = new LinkedHashMap<>();
        for (ItemMenu i : items.todos()) m.put(i.getId(), i);
        return m;
    }

    public synchronized void cerrar() {
        try { cn.close(); } catch (SQLException ignorado) { }
        BaseDatos.apagar();
    }

    public void guardar() { }

    // =================== Usuarios ===================
    public synchronized Usuario login(String u, String clave) throws FideException {
        Usuario x = tx(() -> usuarios.buscar(u));
        if (x != null && x.autenticar(u, clave)) return x;
        throw new FideException("Usuario o contraseña incorrectos.");
    }

    public synchronized void agregarUsuario(Usuario nuevo) throws FideException {
        tx(() -> {
            if (usuarios.existe(nuevo.getUsuario())) throw new FideException("Ese usuario ya existe.");
            usuarios.insertar(nuevo);
            return null;
        });
    }

    public synchronized List<Cajero> cajeros() { return txSinAviso(usuarios::cajeros); }

    public synchronized Cajero buscarCajero(String usuario) throws FideException {
        Usuario u = tx(() -> usuarios.buscar(usuario));
        if (u instanceof Cajero c) return c;
        throw new FideException("No existe el cajero " + usuario + ".");
    }

    public synchronized void actualizarCajero(Cajero c, String nombre, String turno,
                                              String sucursal, String nuevaClave) throws FideException {
        c.actualizar(nombre, turno, sucursal);
        if (nuevaClave != null && !nuevaClave.isEmpty()) c.cambiarContrasena(nuevaClave);
        tx(() -> { usuarios.actualizar(c); return null; });
    }

    public synchronized void cambiarEstado(Usuario u, boolean activo) {
        u.setActivo(activo);
        txSinAviso(() -> { usuarios.actualizarActivo(u); return null; });
    }

    public synchronized Producto agregarProducto(String nombre, String cat, double precio) throws FideException {
        return tx(() -> {
            Producto p = new Producto(items.siguienteId(), nombre, cat, precio);
            items.insertar(p);
            return p;
        });
    }

    public synchronized void actualizarProducto(Producto p, String nombre, String cat, double precio) throws FideException {
        p.actualizar(nombre, cat, precio);
        tx(() -> { items.actualizar(p); return null; });
    }

    public synchronized Producto agregarProducto(String nombre, String cat, String desc, double precio, boolean disponible) throws FideException {
        return tx(() -> {
            Producto p = new Producto(items.siguienteId(), nombre, cat, desc, precio);
            p.setDisponible(disponible);
            items.insertar(p);
            return p;
        });
    }

    public synchronized void actualizarProducto(Producto p, String nombre, String cat, String desc, double precio) throws FideException {
        p.actualizar(nombre, cat, desc, precio);
        tx(() -> { items.actualizar(p); return null; });
    }

    public synchronized void cambiarDisponibilidad(ItemMenu i, boolean disponible) {
        i.setDisponible(disponible);
        txSinAviso(() -> { items.actualizarDisponibilidad(i); return null; });
    }

    public synchronized Combo agregarCombo(String nombre, String desc, Map<Producto, Integer> composicion,
                                           double descuento, boolean disponible) throws FideException {
        return tx(() -> {
            Combo c = new Combo(items.siguienteId(), nombre, desc, composicion, descuento);
            c.setDisponible(disponible);
            items.insertar(c);
            return c;
        });
    }

    public synchronized void actualizarCombo(Combo c, String nombre, String desc, Map<Producto, Integer> composicion,
                                             double descuento, boolean habilitado) throws FideException {
        c.actualizar(nombre, desc, composicion, descuento);
        c.setDisponible(habilitado);
        tx(() -> { items.actualizar(c); return null; });
    }

    public synchronized Combo agregarCombo(String nombre, List<Producto> ps, double desc) throws FideException {
        return tx(() -> {
            Combo c = new Combo(items.siguienteId(), nombre, ps, desc);
            items.insertar(c);
            return c;
        });
    }

    public synchronized List<ItemMenu> items() { return txSinAviso(items::todos); }

    public synchronized ItemMenu buscarItem(int id) throws FideException {
        for (ItemMenu i : tx(items::todos)) if (i.getId() == id) return i;
        throw new FideException("No existe el artículo #" + id + ".");
    }

    public synchronized List<Producto> productos() {
        List<Producto> r = new ArrayList<>();
        for (ItemMenu i : items()) if (i instanceof Producto p) r.add(p);
        return r;
    }

    public synchronized List<Combo> combos() {
        List<Combo> r = new ArrayList<>();
        for (ItemMenu i : items()) if (i instanceof Combo c) r.add(c);
        return r;
    }

    public synchronized void enviarACocina(Pedido p) throws FideException {
        if (p.getLineas().isEmpty()) throw new FideException("El pedido no tiene productos.");
        tx(() -> {
            p.setNumero(pedidos.siguienteNumero());
            pedidos.insertar(p);
            return null;
        });
        for (BlockingQueue<Pedido> q : monitores) q.add(p);
        Bitacora.registrar(Bitacora.Tipo.ACCION, String.format("Pedido #%04d guardado y puesto en %d monitor(es) de cocina.",
                p.getNumero(), monitores.size()));
    }

    public BlockingQueue<Pedido> abrirMonitor() {
        BlockingQueue<Pedido> q = new LinkedBlockingQueue<>();
        monitores.add(q);
        return q;
    }

    public void cerrarMonitor(BlockingQueue<Pedido> q) { monitores.remove(q); }

    public synchronized void cambiarEstadoPedido(Pedido p, EstadoPedido nuevo) throws FideException {
        p.cambiarEstado(nuevo);
        tx(() -> { pedidos.actualizar(p); return null; });
    }

    public synchronized void cancelarPedido(Pedido p) throws FideException {
        if (p.getEstado() != EstadoPedido.PENDIENTE)
            throw new FideException("Solo se puede cancelar un pedido pendiente. Estado actual: " + p.getEstado() + ".");
        cambiarEstadoPedido(p, EstadoPedido.CANCELADO);
    }

    public synchronized List<Pedido> pedidos() { return txSinAviso(() -> pedidos.todos(catalogo())); }

    public synchronized Pedido buscarPedido(int numero) throws FideException {
        Pedido p = tx(() -> pedidos.buscar(numero, catalogo()));
        if (p == null) throw new FideException("No existe el pedido #" + numero + ".");
        return p;
    }

    public synchronized List<Factura> facturas() {
        return txSinAviso(() -> {
            Map<Integer, Pedido> porNumero = new LinkedHashMap<>();
            for (Pedido p : pedidos.todos(catalogo())) porNumero.put(p.getNumero(), p);
            return facturas.todas(porNumero);
        });
    }

    public synchronized Factura facturar(Pedido p, String metodo, double recibido) throws FideException {
        if (p.getEstado() != EstadoPedido.LISTO) throw new FideException("Solo se factura un pedido en estado LISTO.");
        return tx(() -> {
            Factura f = new Factura(facturas.siguienteNumero(), p, metodo, recibido);
            p.cambiarEstado(EstadoPedido.FACTURADO);
            pedidos.actualizar(p);
            facturas.insertar(f);
            return f;
        });
    }
}