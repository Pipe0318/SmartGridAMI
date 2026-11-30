package edu.icesi.smartgrid.ami.comun;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/** Conexion a PostgreSQL y creacion del esquema. */
public record BaseDatos(String url, String usuario, String clave) {

    public static BaseDatos desdeEntorno() {
        return new BaseDatos(Entorno.texto("AMI_DB_URL", "jdbc:postgresql://localhost:5432/ami"),
                Entorno.texto("AMI_DB_USER", "ami"), Entorno.obligatorio("AMI_DB_PASSWORD"));
    }

    public Connection abrir() throws SQLException {
        var p = new Properties();
        p.setProperty("user", usuario);
        p.setProperty("password", clave);
        p.setProperty("reWriteBatchedInserts", "true");
        p.setProperty("connectTimeout", "5");
        p.setProperty("socketTimeout", "60");
        return DriverManager.getConnection(url, p);
    }

    /** Espera a que la base responda (util cuando arrancan todos los contenedores a la vez). */
    public Connection abrirConEspera(int segundos) throws SQLException, InterruptedException {
        SQLException ultima = null;
        for (int i = 0; i < segundos; i++) {
            try { return abrir(); }
            catch (SQLException e) { ultima = e; Thread.sleep(1000); }
        }
        throw ultima == null ? new SQLException("Base no disponible") : ultima;
    }

    /** Crea esquema y tablas; se puede ejecutar varias veces. */
    public void migrar() throws SQLException, InterruptedException {
        try (var in = BaseDatos.class.getResourceAsStream("/schema.sql"); var db = abrirConEspera(60);
             var sentencia = db.createStatement()) {
            sentencia.execute(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) { throw new SQLException("No se pudo leer schema.sql", e); }
    }

    /** Carga (o actualiza) la topologia del piloto y deja una fila de estado por dispositivo. */
    public void cargarTopologia(TopologiaRed red) throws SQLException {
        try (var db = abrir()) {
            db.setAutoCommit(false);
            for (var c : red.circuitos())
                Sql.ejecutar(db, "INSERT INTO rel.circuitos VALUES (?,?,?,?,?) ON CONFLICT (id) DO UPDATE SET zona=EXCLUDED.zona, nombre=EXCLUDED.nombre",
                        c.id(), c.nombre(), c.subestacion(), c.zona(), c.tensionKv());
            for (var t : red.transformadores())
                Sql.ejecutar(db, "INSERT INTO rel.transformadores VALUES (?,?,?,?,?,?,?) ON CONFLICT (id) DO NOTHING",
                        t.id(), t.circuitoId(), t.macromedidorId(), t.capacidadKva(), t.latitud(), t.longitud(), t.barrio());
            for (var m : red.medidores())
                Sql.ejecutar(db, "INSERT INTO rel.medidores VALUES (?,?,?,?,?,?) ON CONFLICT (id) DO NOTHING",
                        m.id(), m.transformadorId(), m.tipoUsuario(), m.latitud(), m.longitud(), m.estrato());
            for (var d : red.dispositivos().entrySet()) {
                Sql.ejecutar(db, "INSERT INTO rel.ultimo_estado(medidor_id,transformador_id) VALUES (?,?) ON CONFLICT DO NOTHING",
                        d.getKey(), d.getValue());
                Sql.ejecutar(db, "INSERT INTO rel.cod_estado(medidor_id,transformador_id,estado_red,codigo) VALUES (?,?,'NORMAL','SIN_DATOS') ON CONFLICT DO NOTHING",
                        d.getKey(), d.getValue());
            }
            db.commit();
        }
    }

    public TopologiaRed leerTopologia() throws SQLException {
        try (var db = abrir()) {
            var circuitos = Sql.consultar(db, "SELECT * FROM rel.circuitos ORDER BY id",
                    r -> new TopologiaRed.Circuito(r.getString(1), r.getString(2), r.getString(3), r.getString(4), r.getDouble(5)));
            var transformadores = Sql.consultar(db, "SELECT * FROM rel.transformadores ORDER BY id",
                    r -> new TopologiaRed.Transformador(r.getString(1), r.getString(2), r.getString(3), r.getDouble(4),
                            r.getDouble(5), r.getDouble(6), r.getString(7)));
            var medidores = Sql.consultar(db, "SELECT * FROM rel.medidores ORDER BY id",
                    r -> new TopologiaRed.Medidor(r.getString(1), r.getString(2), r.getString(3), r.getDouble(4),
                            r.getDouble(5), r.getInt(6)));
            return new TopologiaRed(circuitos, transformadores, medidores);
        }
    }
}
