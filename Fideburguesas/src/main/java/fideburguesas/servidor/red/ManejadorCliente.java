package fideburguesas.servidor.red;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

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
import fideburguesas.servidor.Bitacora;
import fideburguesas.servidor.servicio.Repositorio;

public class ManejadorCliente implements Runnable {
    private static final Set<Comando> LECTURAS =
            EnumSet.of(Comando.CAJEROS, Comando.ITEMS, Comando.PRODUCTOS, Comando.COMBOS, Comando.PEDIDOS, Comando.FACTURAS);

    private final Socket socket;
    private final Repositorio repo = Repositorio.get();
    private final String direccion;
    private volatile boolean monitor;
    private volatile String sesion; // "cajero1 (CAJERO)" cuando alguien inició sesión por esta conexión

    public ManejadorCliente(Socket socket) {
        this.socket = socket;
        this.direccion = String.valueOf(socket.getRemoteSocketAddress()).replaceFirst("^/", "");
    }

    public String descripcion() { return sesion == null ? direccion : sesion + " · " + direccion; }

    public void cerrar() {
        try { socket.close(); } catch (IOException ignorado) { }
    }

    @Override public void run() {
        Bitacora.origen(descripcion());
        Bitacora.registrar(Bitacora.Tipo.RED, "Cliente conectado.");
        try (socket;
             DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
             DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()))) {
            while (true) {
                Object recibido = Mensajes.decodificar(Mensajes.recibir(in));
                if (!(recibido instanceof Solicitud s)) {
                    Mensajes.enviar(out, Mensajes.codificar(Respuesta.fallo("Mensaje no reconocido.")));
                    continue;
                }
                switch (s.comando()) {
                    case ABRIR_MONITOR -> { atenderMonitor(out); return; }
                    default -> {
                        byte[] respuesta;
                        // Se ejecuta y se serializa bajo el mismo candado: el cliente recibe una foto consistente.
                        synchronized (repo) { respuesta = Mensajes.codificar(ejecutar(s)); }
                        Mensajes.enviar(out, respuesta);
                    }
                }
            }
        } catch (EOFException e) {
            // el cliente cerró la conexión
        } catch (IOException e) {
            Bitacora.registrar(Bitacora.Tipo.RED, "Conexión terminada: " + e.getMessage());
        } finally {
            if (sesion != null && !monitor) Bitacora.registrar(Bitacora.Tipo.SESION, "Sesión cerrada de " + sesion + " (el cliente se desconectó).");
            Bitacora.registrar(Bitacora.Tipo.RED, "Cliente desconectado.");
            Bitacora.limpiarContexto();
        }
    }

    private void atenderMonitor(DataOutputStream out) throws IOException {
        BlockingQueue<Pedido> cola = repo.abrirMonitor();
        monitor = true;
        sesion = "Monitor de cocina";
        Bitacora.origen(descripcion());
        Bitacora.registrar(Bitacora.Tipo.SESION, "Monitor de cocina abierto: recibirá los pedidos nuevos en vivo.");
        try {
            Mensajes.enviar(out, Mensajes.codificar(Respuesta.exito(null)));
            while (true) {
                Pedido p = cola.poll(5, TimeUnit.SECONDS);
                byte[] datos;
                if (p == null) datos = Mensajes.codificar("ping"); // detecta clientes que ya no están
                else synchronized (repo) { datos = Mensajes.codificar(p); }
                Mensajes.enviar(out, datos);
                if (p != null) Bitacora.registrar(Bitacora.Tipo.ACCION, "→ Pedido enviado al monitor: " + resumen(p));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            repo.cerrarMonitor(cola);
            Bitacora.registrar(Bitacora.Tipo.SESION, "Monitor de cocina cerrado.");
        }
    }

    private Respuesta ejecutar(Solicitud s) {
        boolean lectura = LECTURAS.contains(s.comando());
        Bitacora.soloLectura(lectura);
        Bitacora.registrar(lectura ? Bitacora.Tipo.LECTURA : Bitacora.Tipo.ACCION,
                "← Recibido " + s.comando() + "(" + argumentos(s) + ")");
        Respuesta r;
        try {
            Object valor = despachar(s);
            r = Respuesta.exito(valor);
            Bitacora.registrar(lectura ? Bitacora.Tipo.LECTURA : Bitacora.Tipo.ACCION, "→ Respuesta OK: " + resumen(valor));
            if (s.comando() == Comando.LOGIN) iniciarSesion((Usuario) valor);
        } catch (FideException e) {
            r = Respuesta.fallo(e.getMessage());
            Bitacora.registrar(lectura ? Bitacora.Tipo.LECTURA : Bitacora.Tipo.ACCION, "→ Respuesta con ERROR: " + e.getMessage());
            if (s.comando() == Comando.LOGIN)
                Bitacora.registrar(Bitacora.Tipo.SESION, "Intento fallido de inicio de sesión con el usuario \"" + s.args()[0] + "\".");
        } catch (RuntimeException e) {
            e.printStackTrace();
            r = Respuesta.fallo("Error interno del servidor: " + e);
            Bitacora.registrar(Bitacora.Tipo.ACCION, "→ ERROR interno: " + e);
        } finally {
            Bitacora.soloLectura(false);
        }
        return r;
    }

    private void iniciarSesion(Usuario u) {
        sesion = u.getUsuario() + " (" + u.getRol() + ")";
        Bitacora.origen(descripcion());
        Bitacora.registrar(Bitacora.Tipo.SESION, "Inicio de sesión correcto: " + u.getNombre() + ", rol " + u.getRol() + ".");
    }

    private static String argumentos(Solicitud s) {
        Object[] a = s.args();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < a.length; i++) {
            if (i > 0) sb.append(", ");
            boolean clave = (s.comando() == Comando.LOGIN && i == 1) || (s.comando() == Comando.ACTUALIZAR_CAJERO && i == 4);
            sb.append(clave ? "****" : resumen(a[i]));
        }
        return sb.toString();
    }

    private static String resumen(Object o) {
        if (o == null) return "null";
        if (o instanceof String t) return "\"" + (t.length() > 40 ? t.substring(0, 39) + "…" : t) + "\"";
        if (o instanceof Pedido p)
            return String.format("Pedido #%04d [%s | %s | %d línea(s) | ₡%,.0f | %s]", p.getNumero(), p.getEstado(),
                    p.getTipo(), p.getLineas().size(), p.getTotal(), p.getCajero());
        if (o instanceof Factura f)
            return String.format("Factura #%06d [pedido #%04d | %s | total ₡%,.0f | vuelto ₡%,.0f]", f.getNumero(),
                    f.getPedido().getNumero(), f.getMetodoPago(), f.getTotal(), f.getVuelto());
        if (o instanceof Cajero c) return "Cajero " + c.getUsuario() + " [" + c.getNombre() + " | " + c.getSucursal() + " | "
                + (c.isActivo() ? "activo" : "inactivo") + "]";
        if (o instanceof Usuario u) return u.getRol() + " " + u.getUsuario();
        if (o instanceof Combo c) return String.format("Combo #%d \"%s\" [%s | ₡%,.0f]", c.getId(), c.getNombre(), c.getResumen(), c.getPrecio());
        if (o instanceof Producto p) return String.format("Producto #%d \"%s\" [%s | ₡%,.0f]", p.getId(), p.getNombre(), p.getCategoria(), p.getPrecio());
        if (o instanceof Collection<?> c) return "lista de " + c.size() + " elemento(s)";
        return String.valueOf(o);
    }

    private Object despachar(Solicitud s) throws FideException {
        Object[] a = s.args();
        switch (s.comando()) {
            case LOGIN: return repo.login((String) a[0], (String) a[1]);
            case AGREGAR_USUARIO: repo.agregarUsuario((Usuario) a[0]); return null;
            case CAJEROS: return new ArrayList<>(repo.cajeros());
            case ACTUALIZAR_CAJERO:
                repo.actualizarCajero(cajero((String) a[0]), (String) a[1], (String) a[2], (String) a[3], (String) a[4]);
                return null;
            case CAMBIAR_ESTADO_USUARIO: repo.cambiarEstado(cajero((String) a[0]), (Boolean) a[1]); return null;

            case AGREGAR_PRODUCTO: return repo.agregarProducto((String) a[0], (String) a[1], (Double) a[2]);
            case AGREGAR_PRODUCTO_COMPLETO:
                return repo.agregarProducto((String) a[0], (String) a[1], (String) a[2], (Double) a[3], (Boolean) a[4]);
            case ACTUALIZAR_PRODUCTO:
                repo.actualizarProducto(producto((Integer) a[0]), (String) a[1], (String) a[2], (Double) a[3]);
                return null;
            case ACTUALIZAR_PRODUCTO_COMPLETO:
                repo.actualizarProducto(producto((Integer) a[0]), (String) a[1], (String) a[2], (String) a[3], (Double) a[4]);
                return null;
            case CAMBIAR_DISPONIBILIDAD: repo.cambiarDisponibilidad(item((Integer) a[0]), (Boolean) a[1]); return null;

            case AGREGAR_COMBO:
                return repo.agregarCombo((String) a[0], (String) a[1], composicion(a[2]), (Double) a[3], (Boolean) a[4]);
            case AGREGAR_COMBO_SIMPLE: {
                List<Producto> ps = new ArrayList<>();
                for (Object id : (List<?>) a[1]) ps.add(producto((Integer) id));
                return repo.agregarCombo((String) a[0], ps, (Double) a[2]);
            }
            case ACTUALIZAR_COMBO:
                repo.actualizarCombo(combo((Integer) a[0]), (String) a[1], (String) a[2], composicion(a[3]),
                        (Double) a[4], (Boolean) a[5]);
                return null;
            case ITEMS: return new ArrayList<>(repo.items());
            case PRODUCTOS: return new ArrayList<>(repo.productos());
            case COMBOS: return new ArrayList<>(repo.combos());

            case ENVIAR_A_COCINA: {
                Pedido p = (Pedido) a[0];
                repo.enviarACocina(p);
                return p;
            }
            case CAMBIAR_ESTADO_PEDIDO: {
                Pedido p = pedido((Integer) a[0]);
                repo.cambiarEstadoPedido(p, (EstadoPedido) a[1]);
                return p;
            }
            case CANCELAR_PEDIDO: {
                Pedido p = pedido((Integer) a[0]);
                repo.cancelarPedido(p);
                return p;
            }
            case PEDIDOS: return new ArrayList<>(repo.pedidos());
            case FACTURAS: return new ArrayList<>(repo.facturas());
            case FACTURAR: {
                Pedido p = pedido((Integer) a[0]);
                p.setCliente((String) a[3]);
                p.setCorreo((String) a[4]);
                return repo.facturar(p, (String) a[1], (Double) a[2]);
            }
            default: throw new FideException("Comando no soportado: " + s.comando());
        }
    }

    private Cajero cajero(String usuario) throws FideException { return repo.buscarCajero(usuario); }

    private ItemMenu item(int id) throws FideException { return repo.buscarItem(id); }

    private Producto producto(int id) throws FideException {
        if (item(id) instanceof Producto p) return p;
        throw new FideException("El artículo #" + id + " no es un producto.");
    }

    private Combo combo(int id) throws FideException {
        if (item(id) instanceof Combo c) return c;
        throw new FideException("El artículo #" + id + " no es un combo.");
    }

    private Pedido pedido(int numero) throws FideException { return repo.buscarPedido(numero); }

    private Map<Producto, Integer> composicion(Object ids) throws FideException {
        Map<Producto, Integer> r = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : ((Map<?, ?>) ids).entrySet()) r.put(producto((Integer) e.getKey()), (Integer) e.getValue());
        return r;
    }
}