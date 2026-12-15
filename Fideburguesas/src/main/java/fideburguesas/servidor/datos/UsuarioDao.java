package fideburguesas.servidor.datos;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import fideburguesas.comun.modelo.Administrador;
import fideburguesas.comun.modelo.Cajero;
import fideburguesas.comun.modelo.Usuario;

public class UsuarioDao {
    private static final String COLUMNAS = "usuario, rol, clave_hash, activo, nombre, cedula, turno, sucursal";
    private final Connection cn;

    public UsuarioDao(Connection cn) { this.cn = cn; }

    public int contar() throws SQLException {
        try (Statement st = cn.createStatement(); ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM usuario")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    public boolean existe(String usuario) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement("SELECT 1 FROM usuario WHERE UPPER(usuario) = UPPER(?)")) {
            ps.setString(1, usuario);
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        }
    }

    public Usuario buscar(String usuario) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement("SELECT " + COLUMNAS + " FROM usuario WHERE usuario = ?")) {
            ps.setString(1, usuario);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? leer(rs) : null; }
        }
    }

    public List<Cajero> cajeros() throws SQLException {
        List<Cajero> r = new ArrayList<>();
        try (Statement st = cn.createStatement();
             ResultSet rs = st.executeQuery("SELECT " + COLUMNAS + " FROM usuario WHERE rol = 'CAJERO' ORDER BY usuario")) {
            while (rs.next()) r.add((Cajero) leer(rs));
        }
        return r;
    }

    public void insertar(Usuario u) throws SQLException {
        String cedula = null, turno = null, sucursal = null;
        if (u instanceof Cajero c) { cedula = c.getCedula(); turno = c.getTurno(); sucursal = c.getSucursal(); }
        try (PreparedStatement ps = cn.prepareStatement("INSERT INTO usuario (" + COLUMNAS + ") VALUES (?,?,?,?,?,?,?,?)")) {
            ps.setString(1, u.getUsuario());
            ps.setString(2, u.getRol());
            ps.setString(3, u.getHash());
            ps.setBoolean(4, u.isActivo());
            ps.setString(5, u.getNombre());
            ps.setString(6, cedula);
            ps.setString(7, turno);
            ps.setString(8, sucursal);
            ps.executeUpdate();
        }
    }

    public void actualizar(Cajero c) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement(
                "UPDATE usuario SET nombre = ?, turno = ?, sucursal = ?, clave_hash = ?, activo = ? WHERE usuario = ?")) {
            ps.setString(1, c.getNombre());
            ps.setString(2, c.getTurno());
            ps.setString(3, c.getSucursal());
            ps.setString(4, c.getHash());
            ps.setBoolean(5, c.isActivo());
            ps.setString(6, c.getUsuario());
            ps.executeUpdate();
        }
    }

    public void actualizarActivo(Usuario u) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement("UPDATE usuario SET activo = ? WHERE usuario = ?")) {
            ps.setBoolean(1, u.isActivo());
            ps.setString(2, u.getUsuario());
            ps.executeUpdate();
        }
    }

    private static Usuario leer(ResultSet rs) throws SQLException {
        String usuario = rs.getString("usuario"), hash = rs.getString("clave_hash");
        boolean activo = rs.getBoolean("activo");
        if ("ADMIN".equals(rs.getString("rol")))
            return Administrador.restaurar(usuario, hash, activo, rs.getString("nombre"));
        return Cajero.restaurar(usuario, hash, activo, rs.getString("cedula"), rs.getString("nombre"),
                rs.getString("turno"), rs.getString("sucursal"));
    }
}