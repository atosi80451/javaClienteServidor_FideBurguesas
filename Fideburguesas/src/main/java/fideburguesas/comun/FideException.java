package fideburguesas.comun;

public class FideException extends Exception {
    public FideException(String m) { super(m); }
    public FideException(String m, Throwable c) { super(m, c); }
}
