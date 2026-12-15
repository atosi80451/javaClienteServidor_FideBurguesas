package fideburguesas.comun.protocolo;

import java.io.Serializable;

public record Respuesta(boolean ok, Object valor, String error) implements Serializable {
    public static Respuesta exito(Object valor) { return new Respuesta(true, valor, null); }
    public static Respuesta fallo(String error) { return new Respuesta(false, null, error); }
}