package fideburguesas.servidor.red;

import fideburguesas.servidor.Bitacora;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ServidorTcp {
    private final int puerto;
    private final Set<ManejadorCliente> clientes = ConcurrentHashMap.newKeySet();
    private volatile ServerSocket servidor;
    private volatile boolean detenido;

    public ServidorTcp(int puerto) { this.puerto = puerto; }

    public int getPuerto() { return puerto; }

    public String direccionLocal() {
        try { return InetAddress.getLocalHost().getHostAddress(); } catch (IOException e) { return "localhost"; }
    }

    public List<String> clientesConectados() {
        List<String> r = new ArrayList<>();
        for (ManejadorCliente c : clientes) r.add(c.descripcion());
        r.sort(String::compareTo);
        return r;
    }

    public void iniciar() throws IOException {
        ExecutorService hilos = Executors.newCachedThreadPool();
        try (ServerSocket ss = new ServerSocket(puerto)) {
            servidor = ss;
            Bitacora.registrar(Bitacora.Tipo.SERVIDOR, "Servidor escuchando en el puerto " + puerto
                    + " (IP local: " + direccionLocal() + ")");
            while (!detenido) {
                Socket socket = ss.accept();
                ManejadorCliente m = new ManejadorCliente(socket);
                clientes.add(m);
                hilos.execute(() -> {
                    try { m.run(); } finally { clientes.remove(m); }
                });
            }
        } catch (SocketException e) {
            if (!detenido) throw e;
        } finally {
            hilos.shutdownNow();
        }
    }

    public void detener() {
        detenido = true;
        try { if (servidor != null) servidor.close(); } catch (IOException ignorado) { }
        for (ManejadorCliente c : clientes) c.cerrar();
        Bitacora.registrar(Bitacora.Tipo.SERVIDOR, "Servidor detenido.");
    }
}