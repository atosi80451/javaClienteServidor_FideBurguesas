package fideburguesas.servidor.datos;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import fideburguesas.comun.modelo.EstadoPedido;
import fideburguesas.comun.modelo.ItemMenu;
import fideburguesas.comun.modelo.LineaPedido;
import fideburguesas.comun.modelo.Pedido;

public class PedidoDao {
    private static final String COLUMNAS = "numero, fecha_hora, estado, cliente, correo, cajero, sucursal, tipo, notas, hora_preparacion, hora_listo";
    private final Connection cn;

    public PedidoDao(Connection cn) { this.cn = cn; }

    public int siguienteNumero() throws SQLException {
        try (Statement st = cn.createStatement(); ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(numero), 0) + 1 FROM pedido")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    public void insertar(Pedido p) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement("INSERT INTO pedido (" + COLUMNAS + ") VALUES (?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setInt(1, p.getNumero());
            ps.setTimestamp(2, Timestamp.valueOf(p.getFechaHora()));
            ps.setString(3, p.getEstado().name());
            ps.setString(4, p.getCliente());
            ps.setString(5, p.getCorreo());
            ps.setString(6, p.getCajero());
            ps.setString(7, p.getSucursal());
            ps.setString(8, p.getTipo());
            ps.setString(9, p.getNotas());
            ps.setTimestamp(10, hora(p.getHoraPreparacion()));
            ps.setTimestamp(11, hora(p.getHoraListo()));
            ps.executeUpdate();
        }
        try (PreparedStatement ps = cn.prepareStatement(
                "INSERT INTO linea_pedido (pedido_numero, linea, item_id, cantidad, precio_unitario) VALUES (?,?,?,?,?)")) {
            int n = 0;
            for (LineaPedido l : p.getLineas()) {
                ps.setInt(1, p.getNumero());
                ps.setInt(2, n++);
                ps.setInt(3, l.getItem().getId());
                ps.setInt(4, l.getCantidad());
                ps.setDouble(5, l.getPrecioUnitario());
                ps.executeUpdate();
            }
        }
    }

    public void actualizar(Pedido p) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement(
                "UPDATE pedido SET estado = ?, cliente = ?, correo = ?, tipo = ?, notas = ?, hora_preparacion = ?, hora_listo = ? WHERE numero = ?")) {
            ps.setString(1, p.getEstado().name());
            ps.setString(2, p.getCliente());
            ps.setString(3, p.getCorreo());
            ps.setString(4, p.getTipo());
            ps.setString(5, p.getNotas());
            ps.setTimestamp(6, hora(p.getHoraPreparacion()));
            ps.setTimestamp(7, hora(p.getHoraListo()));
            ps.setInt(8, p.getNumero());
            ps.executeUpdate();
        }
    }

    public List<Pedido> todos(Map<Integer, ItemMenu> items) throws SQLException {
        return consultar("", null, items);
    }

    public Pedido buscar(int numero, Map<Integer, ItemMenu> items) throws SQLException {
        List<Pedido> r = consultar(" WHERE numero = ?", numero, items);
        return r.isEmpty() ? null : r.get(0);
    }

    private List<Pedido> consultar(String where, Integer numero, Map<Integer, ItemMenu> items) throws SQLException {
        Map<Integer, List<LineaPedido>> lineas = new HashMap<>();
        String filtroLineas = numero == null ? "" : " WHERE pedido_numero = ?";
        try (PreparedStatement ps = cn.prepareStatement(
                "SELECT pedido_numero, item_id, cantidad, precio_unitario FROM linea_pedido" + filtroLineas + " ORDER BY pedido_numero, linea")) {
            if (numero != null) ps.setInt(1, numero);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next())
                    lineas.computeIfAbsent(rs.getInt(1), k -> new ArrayList<>()).add(
                            LineaPedido.restaurar(items.get(rs.getInt(2)), rs.getInt(3), rs.getDouble(4)));
            }
        }
        List<Pedido> r = new ArrayList<>();
        try (PreparedStatement ps = cn.prepareStatement("SELECT " + COLUMNAS + " FROM pedido" + where + " ORDER BY numero")) {
            if (numero != null) ps.setInt(1, numero);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int n = rs.getInt("numero");
                    r.add(Pedido.restaurar(n, rs.getTimestamp("fecha_hora").toLocalDateTime(),
                            EstadoPedido.valueOf(rs.getString("estado")), rs.getString("cliente"), rs.getString("correo"),
                            rs.getString("cajero"), rs.getString("sucursal"), rs.getString("tipo"), rs.getString("notas"),
                            local(rs.getTimestamp("hora_preparacion")), local(rs.getTimestamp("hora_listo")),
                            lineas.getOrDefault(n, new ArrayList<>())));
                }
            }
        }
        return r;
    }

    private static Timestamp hora(LocalDateTime t) { return t == null ? null : Timestamp.valueOf(t); }

    private static LocalDateTime local(Timestamp t) { return t == null ? null : t.toLocalDateTime(); }
}