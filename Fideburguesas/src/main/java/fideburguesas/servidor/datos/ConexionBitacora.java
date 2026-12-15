package fideburguesas.servidor.datos;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.regex.Pattern;

import fideburguesas.servidor.Bitacora;

final class ConexionBitacora {
    private static final Pattern HASH = Pattern.compile("[0-9a-f]{64}");

    private ConexionBitacora() {}

    static Connection envolver(Connection real) {
        return (Connection) Proxy.newProxyInstance(ConexionBitacora.class.getClassLoader(), new Class<?>[]{Connection.class},
                (proxy, m, args) -> {
                    Object r = invocar(real, m, args);
                    switch (m.getName()) {
                        case "prepareStatement": return envolverPreparada((PreparedStatement) r, (String) args[0]);
                        case "createStatement": return envolverSentencia((Statement) r);
                        case "commit": Bitacora.registrar(Bitacora.Tipo.BD, "COMMIT (transacción confirmada)"); break;
                        case "rollback": Bitacora.registrar(Bitacora.Tipo.BD, "ROLLBACK (transacción deshecha)"); break;
                        default: break;
                    }
                    return r;
                });
    }

    private static Object invocar(Object destino, Method m, Object[] args) throws Throwable {
        try { return m.invoke(destino, args); }
        catch (InvocationTargetException e) { throw e.getCause(); }
    }

    private static PreparedStatement envolverPreparada(PreparedStatement real, String sql) {
        TreeMap<Integer, Object> parametros = new TreeMap<>();
        return (PreparedStatement) Proxy.newProxyInstance(ConexionBitacora.class.getClassLoader(),
                new Class<?>[]{PreparedStatement.class}, (proxy, m, args) -> {
                    String n = m.getName();
                    if (n.startsWith("set") && args != null && args.length >= 2 && args[0] instanceof Integer i)
                        parametros.put(i, n.equals("setNull") ? null : args[1]);
                    Object r = invocar(real, m, args);
                    if (args == null || args.length == 0) {
                        if (n.equals("executeUpdate")) {
                            Bitacora.registrar(Bitacora.Tipo.BD, corto(sql) + "  ← datos enviados: " + parametros(parametros)
                                    + "  → " + r + " fila(s) afectada(s)" + completo(sql));
                        } else if (n.equals("executeQuery")) {
                            return envolverResultado((ResultSet) r, corto(sql) + (parametros.isEmpty() ? ""
                                    : "  ← parámetros: " + parametros(parametros)), completo(sql));
                        }
                    }
                    return r;
                });
    }

    private static Statement envolverSentencia(Statement real) {
        return (Statement) Proxy.newProxyInstance(ConexionBitacora.class.getClassLoader(), new Class<?>[]{Statement.class},
                (proxy, m, args) -> {
                    Object r = invocar(real, m, args);
                    if (args != null && args.length == 1 && args[0] instanceof String sql) {
                        if (m.getName().equals("executeUpdate"))
                            Bitacora.registrar(Bitacora.Tipo.BD, corto(sql) + "  → " + r + " fila(s) afectada(s)" + completo(sql));
                        else if (m.getName().equals("executeQuery"))
                            return envolverResultado((ResultSet) r, corto(sql), completo(sql));
                    }
                    return r;
                });
    }

    private static ResultSet envolverResultado(ResultSet real, String sql, String extra) {
        int[] filas = {0};
        StringJoiner muestra = new StringJoiner(" | ");
        boolean[] registrado = {false};
        return (ResultSet) Proxy.newProxyInstance(ConexionBitacora.class.getClassLoader(), new Class<?>[]{ResultSet.class},
                (proxy, m, args) -> {
                    Object r;
                    if (m.getName().equals("close")) {
                        r = invocar(real, m, args);
                        if (!registrado[0]) {
                            registrado[0] = true;
                            Bitacora.registrar(Bitacora.Tipo.BD, sql + "  → " + filas[0] + " fila(s) leída(s)"
                                    + (filas[0] > 0 ? ": " + muestra + (filas[0] > 3 ? " | …" : "") : "") + extra);
                        }
                        return r;
                    }
                    r = invocar(real, m, args);
                    if (m.getName().equals("next") && Boolean.TRUE.equals(r)) {
                        filas[0]++;
                        if (filas[0] <= 3) muestra.add(fila(real));
                    }
                    return r;
                });
    }

    private static String fila(ResultSet rs) {
        try {
            ResultSetMetaData md = rs.getMetaData();
            StringJoiner sj = new StringJoiner(", ", "(", ")");
            for (int i = 1; i <= md.getColumnCount(); i++) {
                String col = md.getColumnLabel(i);
                sj.add(col.equalsIgnoreCase("CLAVE_HASH") ? "***" : valor(rs.getObject(i)));
            }
            return sj.toString();
        } catch (SQLException e) {
            return "(?)";
        }
    }

    private static String parametros(TreeMap<Integer, Object> p) {
        StringJoiner sj = new StringJoiner(", ", "[", "]");
        for (Object v : p.values()) sj.add(valor(v));
        return sj.toString();
    }

    private static String valor(Object v) {
        if (v == null) return "null";
        String s = v.toString();
        if (HASH.matcher(s).matches()) return "***";
        if (s.length() > 40) s = s.substring(0, 39) + "…";
        return v instanceof CharSequence ? "'" + s + "'" : s;
    }

    private static String corto(String sql) {
        String s = compacto(sql);
        java.util.regex.Matcher m = Pattern.compile("^SELECT .*? FROM (\\w+)(.*)$", Pattern.CASE_INSENSITIVE).matcher(s);
        if (m.matches()) {
            String resto = m.group(2).trim();
            int orden = resto.toUpperCase().indexOf("ORDER BY");
            if (orden >= 0) resto = resto.substring(0, orden).trim();
            return "SELECT … FROM " + m.group(1) + (resto.isEmpty() ? "" : " " + resto);
        }
        m = Pattern.compile("^(INSERT INTO \\w+|UPDATE \\w+|DELETE FROM \\w+|CREATE TABLE \\w+)(.*)$", Pattern.CASE_INSENSITIVE).matcher(s);
        if (m.matches()) return m.group(1);
        return s.length() > 70 ? s.substring(0, 69) + "…" : s;
    }

    private static String completo(String sql) { return "\nSQL completo: " + compacto(sql); }

    private static String compacto(String sql) {
        String s = sql.trim().replaceAll("\\s+", " ");
        return s;
    }
}