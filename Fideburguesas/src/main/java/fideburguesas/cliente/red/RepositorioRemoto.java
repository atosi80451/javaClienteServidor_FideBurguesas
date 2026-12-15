package fideburguesas.cliente.red;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;

import fideburguesas.comun.FideException;
import fideburguesas.comun.modelo.Cajero;
import fideburguesas.comun.modelo.Combo;
import fideburguesas.comun.modelo.EstadoPedido;
import fideburguesas.comun.modelo.Factura;
import fideburguesas.comun.modelo.ItemMenu;
import fideburguesas.comun.modelo.Pedido;
import fideburguesas.comun.modelo.Producto;
import fideburguesas.comun.modelo.Usuario;
import fideburguesas.comun.protocolo.Comando;
import fideburguesas.comun.protocolo.Mensajes;
import fideburguesas.comun.protocolo.Respuesta;
import fideburguesas.comun.protocolo.Solicitud;

public class RepositorioRemoto {
    private static RepositorioRemoto instancia;

    private final String host;
    private final int puerto;
    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final Map<BlockingQueue<Pedido>, Socket> monitores = new ConcurrentHashMap<>();

    private RepositorioRemoto(String host, int puerto) throws IOException {
        this.host = host;
        this.puerto = puerto;
        socket = new Socket();
        socket.connect(new InetSocketAddress(host, puerto), 4000);
        socket.setSoTimeout(20000);
        socket.setTcpNoDelay(true);
        in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
    }

    public static synchronized void conectar(String host, int puerto) throws IOException {
        instancia = new RepositorioRemoto(host, puerto);
    }

    public static synchronized RepositorioRemoto get() {
        if (instancia == null) throw new IllegalStateException("El cliente no está conectado al servidor.");
        return instancia;
    }

    private synchronized Object llamar(Comando comando, Object... args) throws FideException {
        try {
            Mensajes.enviar(out, Mensajes.codificar(new Solicitud(comando, args)));
            Respuesta r = (Respuesta) Mensajes.decodificar(Mensajes.recibir(in));
            if (!r.ok()) throw new FideException(r.error());
            return r.valor();
        } catch (IOException e) {
            throw new FideException("Se perdió la conexión con el servidor (" + host + ":" + puerto + "): "
                    + e.getMessage(), e);
        }
    }

    private Object consultar(Comando comando, Object... args) {
        try { return llamar(comando, args); }
        catch (FideException e) { throw new IllegalStateException(e.getMessage(), e); }
    }

    private static Map<Integer, Integer> ids(Map<Producto, Integer> composicion) {
        Map<Integer, Integer> r = new LinkedHashMap<>();
        for (Map.Entry<Producto, Integer> e : composicion.entrySet()) r.put(e.getKey().getId(), e.getValue());
        return r;
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> lista(Object o) { return (List<T>) o; }

    public void guardar() { /* el servidor guarda por su cuenta */ }

    public Usuario login(String u, String clave) throws FideException { return (Usuario) llamar(Comando.LOGIN, u, clave); }

    public void agregarUsuario(Usuario nuevo) throws FideException { llamar(Comando.AGREGAR_USUARIO, nuevo); }

    public List<Cajero> cajeros() { return lista(consultar(Comando.CAJEROS)); }

    public void actualizarCajero(Cajero c, String nombre, String turno, String sucursal, String nuevaClave)
            throws FideException {
        llamar(Comando.ACTUALIZAR_CAJERO, c.getUsuario(), nombre, turno, sucursal, nuevaClave);
        c.actualizar(nombre, turno, sucursal);
        if (nuevaClave != null && !nuevaClave.isEmpty()) c.cambiarContrasena(nuevaClave);
    }

    public void cambiarEstado(Usuario u, boolean activo) {
        consultar(Comando.CAMBIAR_ESTADO_USUARIO, u.getUsuario(), activo);
        u.setActivo(activo);
    }

    public Producto agregarProducto(String nombre, String cat, double precio) throws FideException {
        return (Producto) llamar(Comando.AGREGAR_PRODUCTO, nombre, cat, precio);
    }

    public void actualizarProducto(Producto p, String nombre, String cat, double precio) throws FideException {
        llamar(Comando.ACTUALIZAR_PRODUCTO, p.getId(), nombre, cat, precio);
        p.actualizar(nombre, cat, precio);
    }

    public Producto agregarProducto(String nombre, String cat, String desc, double precio, boolean disponible)
            throws FideException {
        return (Producto) llamar(Comando.AGREGAR_PRODUCTO_COMPLETO, nombre, cat, desc, precio, disponible);
    }

    public void actualizarProducto(Producto p, String nombre, String cat, String desc, double precio)
            throws FideException {
        llamar(Comando.ACTUALIZAR_PRODUCTO_COMPLETO, p.getId(), nombre, cat, desc, precio);
        p.actualizar(nombre, cat, desc, precio);
    }

    public void cambiarDisponibilidad(ItemMenu i, boolean disponible) {
        consultar(Comando.CAMBIAR_DISPONIBILIDAD, i.getId(), disponible);
        i.setDisponible(disponible);
    }

    public Combo agregarCombo(String nombre, String desc, Map<Producto, Integer> composicion, double descuento,
                              boolean disponible) throws FideException {
        return (Combo) llamar(Comando.AGREGAR_COMBO, nombre, desc, ids(composicion), descuento, disponible);
    }

    public void actualizarCombo(Combo c, String nombre, String desc, Map<Producto, Integer> composicion,
                                double descuento, boolean habilitado) throws FideException {
        llamar(Comando.ACTUALIZAR_COMBO, c.getId(), nombre, desc, ids(composicion), descuento, habilitado);
        c.actualizar(nombre, desc, composicion, descuento);
        c.setDisponible(habilitado);
    }

    public Combo agregarCombo(String nombre, List<Producto> ps, double desc) throws FideException {
        List<Integer> ids = new ArrayList<>();
        for (Producto p : ps) ids.add(p.getId());
        return (Combo) llamar(Comando.AGREGAR_COMBO_SIMPLE, nombre, ids, desc);
    }

    public List<ItemMenu> items() { return lista(consultar(Comando.ITEMS)); }

    public List<Producto> productos() { return lista(consultar(Comando.PRODUCTOS)); }

    public List<Combo> combos() { return lista(consultar(Comando.COMBOS)); }

    public void enviarACocina(Pedido p) throws FideException {
        p.copiarEstadoDe((Pedido) llamar(Comando.ENVIAR_A_COCINA, p));
    }

    public void cambiarEstadoPedido(Pedido p, EstadoPedido nuevo) throws FideException {
        p.copiarEstadoDe((Pedido) llamar(Comando.CAMBIAR_ESTADO_PEDIDO, p.getNumero(), nuevo));
    }

    public void cancelarPedido(Pedido p) throws FideException {
        p.copiarEstadoDe((Pedido) llamar(Comando.CANCELAR_PEDIDO, p.getNumero()));
    }

    public List<Factura> facturas() { return lista(consultar(Comando.FACTURAS)); }

    public List<Pedido> pedidos() { return lista(consultar(Comando.PEDIDOS)); }

    public Factura facturar(Pedido p, String metodo, double recibido) throws FideException {
        Factura f = (Factura) llamar(Comando.FACTURAR, p.getNumero(), metodo, recibido, p.getCliente(), p.getCorreo());
        p.copiarEstadoDe(f.getPedido());
        return f;
    }

    public BlockingQueue<Pedido> abrirMonitor() {
        BlockingQueue<Pedido> cola = new LinkedBlockingQueue<>();
        try {
            Socket s = new Socket();
            s.connect(new InetSocketAddress(host, puerto), 4000);
            DataOutputStream o = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
            DataInputStream i = new DataInputStream(new BufferedInputStream(s.getInputStream()));
            Mensajes.enviar(o, Mensajes.codificar(new Solicitud(Comando.ABRIR_MONITOR, new Object[0])));
            Respuesta r = (Respuesta) Mensajes.decodificar(Mensajes.recibir(i));
            if (!r.ok()) throw new IOException(r.error());
            monitores.put(cola, s);
            Thread lector = new Thread(() -> {
                try {
                    while (true) {
                        Object m = Mensajes.decodificar(Mensajes.recibir(i));
                        if (m instanceof Pedido p) cola.add(p);
                    }
                } catch (IOException e) {
                    // monitor cerrado o servidor caído
                }
            }, "monitor-cocina");
            lector.setDaemon(true);
            lector.start();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo abrir el monitor de cocina: " + e.getMessage(), e);
        }
        return cola;
    }

    public void cerrarMonitor(BlockingQueue<Pedido> cola) {
        Socket s = monitores.remove(cola);
        if (s != null) {
            try { s.close(); } catch (IOException ignorado) { }
        }
    }
}