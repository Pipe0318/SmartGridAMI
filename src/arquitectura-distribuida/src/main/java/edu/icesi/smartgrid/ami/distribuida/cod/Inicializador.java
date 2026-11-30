package edu.icesi.smartgrid.ami.distribuida.cod;

import edu.icesi.smartgrid.ami.comun.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Preparacion de la base: esquema, topologia del piloto, roles, usuarios de demostracion,
 * asignaciones y, si ya se calculo el anio, los resultados que consultan las APIs.
 */
public final class Inicializador {
    private Inicializador() { }

    public static void ejecutar() throws Exception {
        var base = BaseDatos.desdeEntorno();
        base.migrar();
        Path datos = Path.of(Entorno.texto("AMI_DATOS", "datos"));
        base.cargarTopologia(TopologiaRed.desdeCsv(datos));
        var red = base.leerTopologia();
        sembrarUsuarios(base, red, Entorno.obligatorio("AMI_CLAVE_DEMO"));
        Path resultados = Path.of(Entorno.texto("AMI_RESULTADOS", "resultados/anual"));
        if (Files.isReadable(resultados.resolve("consumo_medidores.csv"))) cargarHistorico(base, resultados);
        else System.out.println("Sin resultados anuales en " + resultados + " (se pueden cargar despues con 'cargar-historico')");
        System.out.println("Base inicializada: " + red.circuitos().size() + " circuitos, " + red.transformadores().size()
                + " transformadores, " + red.medidores().size() + " medidores");
    }

    static void sembrarUsuarios(BaseDatos base, TopologiaRed red, String clave) throws SQLException {
        if (clave.length() < 8) throw new IllegalArgumentException("AMI_CLAVE_DEMO necesita minimo 8 caracteres");
        var c10 = new C10GestorUsuariosRoles(base);
        c10.sembrarRoles();
        c10.sembrar("admin", "Administradora del sistema", "ADMINISTRADOR", "", clave);
        c10.sembrar("analista", "Analista de perdidas", "ANALISTA", "", clave);
        c10.sembrar("despacho", "Despacho de cuadrillas", "DESPACHADOR", "", clave);
        var c6 = new C6GestorTopologia(red, null);
        var c5 = new C5GestorAsignaciones(base, c6, c10, null);
        var circuitos = red.circuitos();
        // R9: los 30 ingenieros operadores, repartidos por turnos entre los circuitos
        for (int i = 1; i <= 30; i++) {
            String usuario = String.format("op%02d", i);
            c10.sembrar(usuario, "Ingeniero operador " + i, "OPERADOR", "", clave);
            var circuito = circuitos.get((i - 1) % circuitos.size());
            if (i % 5 == 0) c5.sembrar(usuario, "ZONA", circuito.zona());
            else c5.sembrar(usuario, "CIRCUITO", circuito.id());
        }
        for (int i = 1; i <= 5; i++)
            c10.sembrar(String.format("cuad%02d", i), "Cuadrilla " + i, "CUADRILLA", "", clave);
        c10.sembrar("ciudadano", "Usuario residencial", "CIUDADANO", red.medidores().getFirst().id(), clave);
        String comerciales = red.medidores().stream().filter(m -> m.tipoUsuario().equals("Comercial")).limit(5)
                .map(TopologiaRed.Medidor::id).collect(Collectors.joining(";"));
        c10.sembrar("empresa", "Empresa usuaria", "EMPRESA", comerciales, clave);
        c10.sembrar("creg", "Comision de Regulacion (CREG)", "REGULADOR", "", clave);
        c10.sembrar("sspd", "Superintendencia de Servicios Publicos", "REGULADOR", "", clave);
    }

    /** Carga consumo y calidad mensual calculados por C8 (o por el monolito; dan lo mismo). */
    public static void cargarHistorico(BaseDatos base, Path carpeta) throws Exception {
        var consumo = TopologiaRed.filas(carpeta.resolve("consumo_medidores.csv"));
        var calidad = TopologiaRed.filas(carpeta.resolve("calidad_transformadores.csv"));
        try (var db = base.abrir()) {
            db.setAutoCommit(false);
            try (var p = db.prepareStatement("INSERT INTO rel.consumo_mensual VALUES (?,?,?,?,?) "
                    + "ON CONFLICT (medidor_id,mes) DO UPDATE SET energia_kwh=EXCLUDED.energia_kwh, muestras=EXCLUDED.muestras")) {
                for (var f : consumo) {
                    p.setString(1, f.get("meter_id"));
                    p.setString(2, f.get("transformer_id"));
                    p.setString(3, f.get("mes"));
                    p.setBigDecimal(4, new java.math.BigDecimal(f.get("energia_kwh")));
                    p.setLong(5, Long.parseLong(f.get("muestras")));
                    p.addBatch();
                }
                p.executeBatch();
            }
            try (var p = db.prepareStatement("INSERT INTO rel.calidad_mensual VALUES (?,?,?,?,?,?) "
                    + "ON CONFLICT (transformador_id,mes) DO UPDATE SET muestras=EXCLUDED.muestras, "
                    + "fuera_tension=EXCLUDED.fuera_tension, sin_servicio=EXCLUDED.sin_servicio, manipulacion=EXCLUDED.manipulacion")) {
                for (var f : calidad) {
                    p.setString(1, f.get("transformer_id"));
                    p.setString(2, f.get("mes"));
                    int i = 3;
                    for (String c : List.of("muestras", "muestras_fuera_tension", "muestras_sin_servicio", "muestras_manipulacion"))
                        p.setLong(i++, Long.parseLong(f.get(c)));
                    p.addBatch();
                }
                p.executeBatch();
            }
            Path eventos = Path.of(Entorno.texto("AMI_DATOS", "datos")).resolve("eventos_cuadrillas.csv");
            if (Files.isReadable(eventos)) cargarReportes(db, eventos);
            db.commit();
        }
        System.out.println("Historico cargado: " + consumo.size() + " consumos mensuales, " + calidad.size() + " filas de calidad");
    }

    /** Reportes de cuadrilla del anio historico (R1). Se guardan tal cual vienen. */
    private static void cargarReportes(java.sql.Connection db, Path archivo) throws Exception {
        for (var f : TopologiaRed.filas(archivo)) {
            String medidor = f.get("meter_id").startsWith("MACRO-T") ? "MACRO-" + f.get("transformer_id") : f.get("meter_id");
            Sql.ejecutar(db, "INSERT INTO ev.reportes VALUES (?,?,?,?,?,?,?) ON CONFLICT DO NOTHING", f.get("id_reporte"),
                    f.get("tecnico_id"), f.get("transformer_id"), medidor, f.get("tipo_evento"),
                    java.sql.Timestamp.valueOf(DecodificadorR12.fecha(f.get("fecha_hora"))),
                    "prioridad " + f.get("prioridad") + ", estado " + f.get("estado_atencion"));
        }
    }
}
