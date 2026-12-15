package fideburguesas.servidor.datos;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import fideburguesas.comun.FideException;
import fideburguesas.comun.modelo.Combo;
import fideburguesas.comun.modelo.ItemMenu;
import fideburguesas.comun.modelo.Producto;

public class ItemDao {
    private final Connection cn;

    public ItemDao(Connection cn) { this.cn = cn; }

    public int siguienteId() throws SQLException {
        try (Statement st = cn.createStatement(); ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(id), 0) + 1 FROM item")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    public List<ItemMenu> todos() throws SQLException, FideException {
        Map<Integer, ItemMenu> porId = new LinkedHashMap<>();
        List<Object[]> combos = new ArrayList<>();
        try (Statement st = cn.createStatement();
             ResultSet rs = st.executeQuery("SELECT id, tipo, nombre, disponible, descripcion, categoria, precio_base, descuento FROM item ORDER BY id")) {
            while (rs.next()) {
                int id = rs.getInt("id");
                if ("P".equals(rs.getString("tipo"))) {
                    Producto p = new Producto(id, rs.getString("nombre"), rs.getString("categoria"),
                            rs.getString("descripcion"), rs.getDouble("precio_base"));
                    p.setDisponible(rs.getBoolean("disponible"));
                    porId.put(id, p);
                } else {
                    combos.add(new Object[]{id, rs.getString("nombre"), rs.getString("descripcion"),
                            rs.getDouble("descuento"), rs.getBoolean("disponible")});
                    porId.put(id, null);
                }
            }
        }
        Map<Integer, Map<Producto, Integer>> composiciones = new HashMap<>();
        try (Statement st = cn.createStatement();
             ResultSet rs = st.executeQuery("SELECT combo_id, producto_id, cantidad FROM combo_producto ORDER BY combo_id, orden")) {
            while (rs.next())
                composiciones.computeIfAbsent(rs.getInt(1), k -> new LinkedHashMap<>())
                        .put((Producto) porId.get(rs.getInt(2)), rs.getInt(3));
        }
        for (Object[] c : combos) {
            int id = (Integer) c[0];
            porId.put(id, Combo.restaurar(id, (String) c[1], (String) c[2],
                    composiciones.getOrDefault(id, new LinkedHashMap<>()), (Double) c[3], (Boolean) c[4]));
        }
        return new ArrayList<>(porId.values());
    }

    public void insertar(ItemMenu item) throws SQLException {
        if (item instanceof Producto p) {
            try (PreparedStatement ps = cn.prepareStatement(
                    "INSERT INTO item (id, tipo, nombre, disponible, descripcion, categoria, precio_base) VALUES (?,?,?,?,?,?,?)")) {
                ps.setInt(1, p.getId());
                ps.setString(2, "P");
                ps.setString(3, p.getNombre());
                ps.setBoolean(4, p.isDisponible());
                ps.setString(5, p.getDescripcion());
                ps.setString(6, p.getCategoria());
                ps.setDouble(7, p.getPrecio());
                ps.executeUpdate();
            }
        } else if (item instanceof Combo c) {
            try (PreparedStatement ps = cn.prepareStatement(
                    "INSERT INTO item (id, tipo, nombre, disponible, descripcion, descuento) VALUES (?,?,?,?,?,?)")) {
                ps.setInt(1, c.getId());
                ps.setString(2, "C");
                ps.setString(3, c.getNombre());
                ps.setBoolean(4, c.isHabilitado());
                ps.setString(5, c.getDescripcion());
                ps.setDouble(6, c.getDescuento());
                ps.executeUpdate();
            }
            guardarComposicion(c);
        }
    }

    public void actualizar(ItemMenu item) throws SQLException {
        if (item instanceof Producto p) {
            try (PreparedStatement ps = cn.prepareStatement(
                    "UPDATE item SET nombre = ?, disponible = ?, descripcion = ?, categoria = ?, precio_base = ? WHERE id = ?")) {
                ps.setString(1, p.getNombre());
                ps.setBoolean(2, p.isDisponible());
                ps.setString(3, p.getDescripcion());
                ps.setString(4, p.getCategoria());
                ps.setDouble(5, p.getPrecio());
                ps.setInt(6, p.getId());
                ps.executeUpdate();
            }
        } else if (item instanceof Combo c) {
            try (PreparedStatement ps = cn.prepareStatement(
                    "UPDATE item SET nombre = ?, disponible = ?, descripcion = ?, descuento = ? WHERE id = ?")) {
                ps.setString(1, c.getNombre());
                ps.setBoolean(2, c.isHabilitado());
                ps.setString(3, c.getDescripcion());
                ps.setDouble(4, c.getDescuento());
                ps.setInt(5, c.getId());
                ps.executeUpdate();
            }
            try (PreparedStatement ps = cn.prepareStatement("DELETE FROM combo_producto WHERE combo_id = ?")) {
                ps.setInt(1, c.getId());
                ps.executeUpdate();
            }
            guardarComposicion(c);
        }
    }

    public void actualizarDisponibilidad(ItemMenu item) throws SQLException {
        boolean habilitado = item instanceof Combo c ? c.isHabilitado() : item.isDisponible();
        try (PreparedStatement ps = cn.prepareStatement("UPDATE item SET disponible = ? WHERE id = ?")) {
            ps.setBoolean(1, habilitado);
            ps.setInt(2, item.getId());
            ps.executeUpdate();
        }
    }

    private void guardarComposicion(Combo c) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement(
                "INSERT INTO combo_producto (combo_id, producto_id, cantidad, orden) VALUES (?,?,?,?)")) {
            int orden = 0;
            for (Map.Entry<Producto, Integer> e : c.getComposicion().entrySet()) {
                ps.setInt(1, c.getId());
                ps.setInt(2, e.getKey().getId());
                ps.setInt(3, e.getValue());
                ps.setInt(4, orden++);
                ps.executeUpdate();
            }
        }
    }
}