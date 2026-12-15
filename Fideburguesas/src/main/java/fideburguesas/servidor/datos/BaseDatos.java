package fideburguesas.servidor.datos;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

import fideburguesas.servidor.Bitacora;

public final class BaseDatos {
    private BaseDatos() {}

    public static String carpeta() { return System.getProperty("fide.bd", "data/fideburguesas"); }

    public static Connection abrir() throws SQLException {
        try {
            Path padre = Paths.get(carpeta()).toAbsolutePath().getParent();
            Files.createDirectories(padre);
            System.setProperty("derby.stream.error.file", padre.resolve("derby.log").toString());
        } catch (IOException e) {
            throw new SQLException("No se pudo crear la carpeta de la base de datos: " + e.getMessage(), e);
        }
        try { Class.forName("org.apache.derby.jdbc.EmbeddedDriver"); }
        catch (ClassNotFoundException e) { throw new SQLException("Falta la librería de Apache Derby (revisa el pom.xml).", e); }
        Connection real = DriverManager.getConnection("jdbc:derby:" + carpeta() + ";create=true");
        real.setAutoCommit(false); // cada operación del servidor es una transacción: commit o rollback
        Bitacora.registrar(Bitacora.Tipo.BD, "Base de datos Derby abierta en " + carpeta());
        Connection cn = ConexionBitacora.envolver(real); // a partir de aquí cada sentencia SQL queda registrada
        crearEsquema(cn);
        return cn;
    }

    public static void apagar() {
        try { DriverManager.getConnection("jdbc:derby:;shutdown=true"); }
        catch (SQLException esperado) { /* Derby siempre responde con una excepción al apagarse */ }
    }

    private static boolean existe(Connection cn, String tabla) throws SQLException {
        try (var rs = cn.getMetaData().getTables(null, null, tabla.toUpperCase(), new String[]{"TABLE"})) {
            return rs.next();
        }
    }

    private static void crearEsquema(Connection cn) throws SQLException {
        String[][] tablas = {
            {"USUARIO", """
                CREATE TABLE usuario (
                  usuario    VARCHAR(50)  NOT NULL PRIMARY KEY,
                  rol        VARCHAR(10)  NOT NULL,
                  clave_hash VARCHAR(64)  NOT NULL,
                  activo     BOOLEAN      NOT NULL DEFAULT TRUE,
                  nombre     VARCHAR(100) NOT NULL,
                  cedula     VARCHAR(20),
                  turno      VARCHAR(20),
                  sucursal   VARCHAR(60))"""},
            {"ITEM", """
                CREATE TABLE item (
                  id          INT          NOT NULL PRIMARY KEY,
                  tipo        CHAR(1)      NOT NULL,
                  nombre      VARCHAR(100) NOT NULL,
                  disponible  BOOLEAN      NOT NULL DEFAULT TRUE,
                  descripcion VARCHAR(300),
                  categoria   VARCHAR(50),
                  precio_base DOUBLE,
                  descuento   DOUBLE)"""},
            {"COMBO_PRODUCTO", """
                CREATE TABLE combo_producto (
                  combo_id    INT NOT NULL REFERENCES item(id),
                  producto_id INT NOT NULL REFERENCES item(id),
                  cantidad    INT NOT NULL,
                  orden       INT NOT NULL,
                  PRIMARY KEY (combo_id, producto_id))"""},
            {"PEDIDO", """
                CREATE TABLE pedido (
                  numero           INT          NOT NULL PRIMARY KEY,
                  fecha_hora       TIMESTAMP    NOT NULL,
                  estado           VARCHAR(20)  NOT NULL,
                  cliente          VARCHAR(100),
                  correo           VARCHAR(100),
                  cajero           VARCHAR(100) NOT NULL,
                  sucursal         VARCHAR(60)  NOT NULL,
                  tipo             VARCHAR(60),
                  notas            VARCHAR(300),
                  hora_preparacion TIMESTAMP,
                  hora_listo       TIMESTAMP)"""},
            {"LINEA_PEDIDO", """
                CREATE TABLE linea_pedido (
                  pedido_numero   INT    NOT NULL REFERENCES pedido(numero),
                  linea           INT    NOT NULL,
                  item_id         INT    NOT NULL REFERENCES item(id),
                  cantidad        INT    NOT NULL,
                  precio_unitario DOUBLE NOT NULL,
                  PRIMARY KEY (pedido_numero, linea))"""},
            {"FACTURA", """
                CREATE TABLE factura (
                  numero        INT         NOT NULL PRIMARY KEY,
                  pedido_numero INT         NOT NULL UNIQUE REFERENCES pedido(numero),
                  fecha         TIMESTAMP   NOT NULL,
                  subtotal      DOUBLE      NOT NULL,
                  impuesto      DOUBLE      NOT NULL,
                  total         DOUBLE      NOT NULL,
                  recibido      DOUBLE      NOT NULL,
                  vuelto        DOUBLE      NOT NULL,
                  metodo_pago   VARCHAR(20) NOT NULL)"""}
        };
        try (Statement st = cn.createStatement()) {
            for (String[] t : tablas) if (!existe(cn, t[0])) st.executeUpdate(t[1]);
        }
        cn.commit();
    }
}