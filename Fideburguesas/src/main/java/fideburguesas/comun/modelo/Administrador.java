package fideburguesas.comun.modelo;

import fideburguesas.comun.FideException;

public class Administrador extends Usuario {
    private static final long serialVersionUID = 1L;
    private final String nombre;
    public Administrador(String usuario, String clave, String nombre) throws FideException { super(usuario, clave); this.nombre = nombre; }
    private Administrador(String usuario, String hash, boolean activo, String nombre) {
        super(usuario, hash, activo); this.nombre = nombre;
    }
    /** Reconstruye un administrador guardado en la base de datos. */
    public static Administrador restaurar(String usuario, String hash, boolean activo, String nombre) {
        return new Administrador(usuario, hash, activo, nombre);
    }
    @Override public String getRol() { return "ADMIN"; }
    @Override public String getNombre() { return nombre; }
}