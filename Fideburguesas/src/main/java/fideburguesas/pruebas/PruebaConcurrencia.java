package fideburguesas.pruebas;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import fideburguesas.comun.FideException;
import fideburguesas.comun.modelo.EstadoPedido;
import fideburguesas.comun.modelo.Factura;
import fideburguesas.comun.modelo.ItemMenu;
import fideburguesas.comun.modelo.Pedido;
import fideburguesas.servidor.servicio.Repositorio;

public class PruebaConcurrencia {
    private static final String BD = "data/prueba-concurrencia";
    private static final int CAJAS = 8, PEDIDOS_POR_CAJA = 20;

    public static void main(String[] args) throws Exception {
        fideburguesas.servidor.Bitacora.consola(false); // sin esto se imprimiría cada sentencia SQL
        System.setProperty("fide.bd", BD);
        borrar(new File(BD));
        Repositorio repo = Repositorio.get();
        ItemMenu item = repo.items().get(0);

        System.out.println("Prueba 1: " + CAJAS + " cajas simultáneas, " + PEDIDOS_POR_CAJA + " pedidos cada una");
        ExecutorService cajas = Executors.newFixedThreadPool(CAJAS);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<Void>> tareas = new ArrayList<>();
        for (int c = 1; c <= CAJAS; c++) {
            final int caja = c;
            Callable<Void> trabajo = () -> {
                salida.await(); // todas las cajas arrancan en el mismo instante
                for (int i = 0; i < PEDIDOS_POR_CAJA; i++) {
                    Pedido p = new Pedido("Caja " + caja, "Centro");
                    p.agregarLinea(item, 1 + i % 3);
                    repo.enviarACocina(p);
                    repo.cambiarEstadoPedido(p, EstadoPedido.EN_PREPARACION);
                    repo.cambiarEstadoPedido(p, EstadoPedido.LISTO);
                    repo.facturar(p, "Efectivo", p.getTotal());
                }
                return null;
            };
            tareas.add(cajas.submit(trabajo));
        }
        salida.countDown();
        for (Future<Void> t : tareas) t.get();
        cajas.shutdown();

        int esperado = CAJAS * PEDIDOS_POR_CAJA;
        Set<Integer> numPedidos = new HashSet<>(), numFacturas = new HashSet<>();
        for (Pedido p : repo.pedidos()) numPedidos.add(p.getNumero());
        for (Factura f : repo.facturas()) numFacturas.add(f.getNumero());
        boolean ok1 = repo.pedidos().size() == esperado && numPedidos.size() == esperado
                && repo.facturas().size() == esperado && numFacturas.size() == esperado;
        System.out.println("  Pedidos creados: " + repo.pedidos().size() + " | consecutivos distintos: " + numPedidos.size());
        System.out.println("  Facturas emitidas: " + repo.facturas().size() + " | consecutivos distintos: " + numFacturas.size());
        System.out.println("  Resultado: " + (ok1 ? "OK, ningún consecutivo se repite" : "FALLO"));

        System.out.println("Prueba 2: 5 cajas facturan el mismo pedido a la vez");
        Pedido unico = new Pedido("Caja X", "Centro");
        unico.agregarLinea(item, 1);
        repo.enviarACocina(unico);
        repo.cambiarEstadoPedido(unico, EstadoPedido.EN_PREPARACION);
        repo.cambiarEstadoPedido(unico, EstadoPedido.LISTO);
        AtomicInteger exitos = new AtomicInteger(), rechazos = new AtomicInteger();
        correrEnParalelo(5, () -> {
            try { repo.facturar(unico, "Efectivo", unico.getTotal()); exitos.incrementAndGet(); }
            catch (FideException e) { rechazos.incrementAndGet(); }
        });
        boolean ok2 = exitos.get() == 1 && rechazos.get() == 4;
        System.out.println("  Facturas emitidas: " + exitos + " | rechazadas: " + rechazos);
        System.out.println("  Resultado: " + (ok2 ? "OK, el pedido se factura una sola vez" : "FALLO"));

        System.out.println("Prueba 3: cancelar y preparar el mismo pedido a la vez");
        Pedido disputado = new Pedido("Caja Y", "Centro");
        disputado.agregarLinea(item, 1);
        repo.enviarACocina(disputado);
        AtomicInteger ganadores = new AtomicInteger();
        CountDownLatch inicio = new CountDownLatch(1);
        Thread cancela = new Thread(() -> {
            try { inicio.await(); repo.cancelarPedido(disputado); ganadores.incrementAndGet(); }
            catch (Exception e) { /* perdió la carrera */ }
        });
        Thread prepara = new Thread(() -> {
            try { inicio.await(); repo.cambiarEstadoPedido(disputado, EstadoPedido.EN_PREPARACION); ganadores.incrementAndGet(); }
            catch (Exception e) { /* perdió la carrera */ }
        });
        cancela.start(); prepara.start(); inicio.countDown(); cancela.join(); prepara.join();
        boolean ok3 = ganadores.get() == 1;
        System.out.println("  Estado final: " + disputado.getEstado() + " | operaciones aceptadas: " + ganadores);
        System.out.println("  Resultado: " + (ok3 ? "OK, solo una operación gana" : "FALLO"));

        repo.cerrar();
        borrar(new File(BD));
        System.out.println(ok1 && ok2 && ok3 ? "TODAS LAS PRUEBAS PASARON" : "HAY PRUEBAS FALLIDAS");
        System.exit(ok1 && ok2 && ok3 ? 0 : 1);
    }

    private static void correrEnParalelo(int hilos, Runnable tarea) throws InterruptedException {
        CountDownLatch ya = new CountDownLatch(1);
        List<Thread> ts = new ArrayList<>();
        for (int i = 0; i < hilos; i++) {
            Thread t = new Thread(() -> { try { ya.await(); } catch (InterruptedException e) { return; } tarea.run(); });
            ts.add(t);
            t.start();
        }
        ya.countDown();
        for (Thread t : ts) t.join();
    }

    private static void borrar(File f) {
        File[] hijos = f.listFiles();
        if (hijos != null) for (File h : hijos) borrar(h);
        f.delete();
    }
}