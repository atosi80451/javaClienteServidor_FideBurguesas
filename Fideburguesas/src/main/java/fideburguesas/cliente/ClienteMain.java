package fideburguesas.cliente;

import java.io.IOException;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import fideburguesas.cliente.red.RepositorioRemoto;
import fideburguesas.cliente.ui.LoginFrame;
import fideburguesas.comun.protocolo.Mensajes;

public class ClienteMain {
    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : System.getProperty("fide.host", "localhost");
        int puerto = args.length > 1 ? Integer.parseInt(args[1])
                : Integer.getInteger("fide.puerto", Mensajes.PUERTO_POR_DEFECTO);
        try {
            RepositorioRemoto.conectar(host, puerto);
        } catch (IOException e) {
            JOptionPane.showMessageDialog(null, "No se pudo conectar con el servidor " + host + ":" + puerto
                    + ".\n¿Está iniciado el servidor?\n\n" + e.getMessage(), "FideBurguesas", JOptionPane.ERROR_MESSAGE);
            return;
        }
        SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
    }
}