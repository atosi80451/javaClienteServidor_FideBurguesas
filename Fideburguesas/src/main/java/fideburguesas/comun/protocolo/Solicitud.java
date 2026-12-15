package fideburguesas.comun.protocolo;

import java.io.Serializable;

public record Solicitud(Comando comando, Object[] args) implements Serializable {
}