package fideburguesas.comun.protocolo;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InvalidClassException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;

public final class Mensajes {
    public static final int PUERTO_POR_DEFECTO = 5050;
    private static final int MAXIMO = 32 * 1024 * 1024;
    private static final ObjectInputFilter FILTRO = ObjectInputFilter.Config.createFilter(
            "maxdepth=100;fideburguesas.**;java.lang.*;java.util.*;java.time.*;!*");

    private Mensajes() {}

    public static byte[] codificar(Object o) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) { out.writeObject(o); }
        return bytes.toByteArray();
    }

    public static Object decodificar(byte[] datos) throws IOException {
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(datos))) {
            in.setObjectInputFilter(FILTRO);
            return in.readObject();
        } catch (ClassNotFoundException e) {
            throw new InvalidClassException("Clase desconocida: " + e.getMessage());
        }
    }

    public static void enviar(DataOutputStream out, byte[] datos) throws IOException {
        out.writeInt(datos.length);
        out.write(datos);
        out.flush();
    }

    public static byte[] recibir(DataInputStream in) throws IOException {
        int largo = in.readInt();
        if (largo < 0 || largo > MAXIMO) throw new IOException("Mensaje con tamaño inválido: " + largo);
        byte[] datos = new byte[largo];
        in.readFully(datos);
        return datos;
    }
}