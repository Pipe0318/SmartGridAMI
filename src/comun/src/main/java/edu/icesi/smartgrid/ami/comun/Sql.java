package edu.icesi.smartgrid.ami.comun;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Ayudas minimas sobre JDBC, siempre con parametros (nada de concatenar valores). */
public final class Sql {
    private Sql() { }

    @FunctionalInterface public interface Fila<T> { T leer(ResultSet r) throws SQLException; }

    public static PreparedStatement preparar(Connection db, String sql, Object... valores) throws SQLException {
        var p = db.prepareStatement(sql);
        try {
            for (int i = 0; i < valores.length; i++) p.setObject(i + 1, valores[i]);
            return p;
        } catch (SQLException e) { p.close(); throw e; }
    }

    public static int ejecutar(Connection db, String sql, Object... valores) throws SQLException {
        try (var p = preparar(db, sql, valores)) { return p.executeUpdate(); }
    }

    public static <T> List<T> consultar(Connection db, String sql, Fila<T> fila, Object... valores) throws SQLException {
        try (var p = preparar(db, sql, valores); var r = p.executeQuery()) {
            var lista = new ArrayList<T>();
            while (r.next()) lista.add(fila.leer(r));
            return lista;
        }
    }

    /** Cada fila como columna -> valor, comodo para responder JSON. */
    public static List<Map<String, Object>> mapas(Connection db, String sql, Object... valores) throws SQLException {
        return consultar(db, sql, r -> {
            var mapa = new LinkedHashMap<String, Object>();
            var meta = r.getMetaData();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                Object v = r.getObject(i);
                mapa.put(meta.getColumnLabel(i), v instanceof java.sql.Timestamp || v instanceof java.sql.Date
                        || v instanceof java.time.temporal.Temporal ? r.getString(i) : v);
            }
            return mapa;
        }, valores);
    }
}
