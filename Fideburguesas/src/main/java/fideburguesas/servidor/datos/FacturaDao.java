package fideburguesas.servidor.datos;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import fideburguesas.comun.modelo.Factura;
import fideburguesas.comun.modelo.Pedido;

public class FacturaDao {
    private final Connection cn;

    public FacturaDao(Connection cn) { this.cn = cn; }

    public int siguienteNumero() throws SQLException {
        try (Statement st = cn.createStatement(); ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(numero), 0) + 1 FROM factura")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    public void insertar(Factura f) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement(
                "INSERT INTO factura (numero, pedido_numero, fecha, subtotal, impuesto, total, recibido, vuelto, metodo_pago) VALUES (?,?,?,?,?,?,?,?,?)")) {
            ps.setInt(1, f.getNumero());
            ps.setInt(2, f.getPedido().getNumero());
            ps.setTimestamp(3, Timestamp.valueOf(f.getFecha()));
            ps.setDouble(4, f.getSubtotal());
            ps.setDouble(5, f.getImpuesto());
            ps.setDouble(6, f.getTotal());
            ps.setDouble(7, f.getRecibido());
            ps.setDouble(8, f.getVuelto());
            ps.setString(9, f.getMetodoPago());
            ps.executeUpdate();
        }
    }

    public List<Factura> todas(Map<Integer, Pedido> pedidosPorNumero) throws SQLException {
        List<Factura> r = new ArrayList<>();
        try (Statement st = cn.createStatement();
             ResultSet rs = st.executeQuery("SELECT numero, pedido_numero, fecha, subtotal, impuesto, total, recibido, vuelto, metodo_pago FROM factura ORDER BY numero")) {
            while (rs.next())
                r.add(Factura.restaurar(rs.getInt(1), pedidosPorNumero.get(rs.getInt(2)), rs.getTimestamp(3).toLocalDateTime(),
                        rs.getDouble(4), rs.getDouble(5), rs.getDouble(6), rs.getDouble(7), rs.getDouble(8), rs.getString(9)));
        }
        return r;
    }
}