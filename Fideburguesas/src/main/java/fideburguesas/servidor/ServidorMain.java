package fideburguesas.servidor;

import java.awt.GraphicsEnvironment;
import java.net.BindException;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import fideburguesas.comun.protocolo.Mensajes;
import fideburguesas.servidor.datos.BaseDatos;
import fideburguesas.servidor.red.ServidorTcp;
import fideburguesas.servidor.servicio.Repositorio;
import fideburguesas.servidor.ui.VentanaServidor;

public class ServidorMain {
    public static void main(String[] args) throws Exception {
        int puerto = args.length > 0 ? Integer.parseInt(args[0])
                : Integer.getInteger("fide.puerto", Mensajes.PUERTO_POR_DEFECTO);
        boolean conVentana = !GraphicsEnvironment.isHeadless() && !Boolean.getBoolean("fide.sinventana");
        ServidorTcp tcp = new ServidorTcp(puerto);

        if (conVentana)
            SwingUtilities.invokeAndWait(() -> new VentanaServidor(tcp).setVisible(true));

        Bitacora.registrar(Bitacora.Tipo.SERVIDOR, "Iniciando el servidor FideBurguesas...");
        Repositorio repo;
        try {
            repo = Repositorio.get(); 
        } catch (IllegalStateException e) {
            fallar(conVentana, "No se pudo abrir la base de datos", e.getMessage());
            return;
        }
        Bitacora.registrar(Bitacora.Tipo.SERVIDOR, "Base de datos lista en " + BaseDatos.carpeta());
        Runtime.getRuntime().addShutdownHook(new Thread(repo::cerrar));
        try {
            tcp.iniciar();
        } catch (BindException e) {
            fallar(conVentana, "No se pudo iniciar el servidor",
                    "El puerto " + puerto + " ya está en uso. ¿Hay otro servidor corriendo?");
        }
    }

    private static void fallar(boolean conVentana, String titulo, String mensaje) {
        Bitacora.registrar(Bitacora.Tipo.SERVIDOR, titulo + ": " + mensaje);
        if (conVentana) JOptionPane.showMessageDialog(null, mensaje, titulo, JOptionPane.ERROR_MESSAGE);
        System.exit(1);
    }
}