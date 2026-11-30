package edu.icesi.smartgrid.ami.comun;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

/**
 * R1: categorias y prioridades parametrizadas. Se cargan de un archivo, asi se pueden
 * cambiar sin recompilar (AMI_CATALOGO_EVENTOS apunta a un .properties propio).
 */
public final class CatalogoEventos {
    /** prioridad 1 = critica ... 4 = informativa */
    public record Regla(String categoria, int prioridad, EstadoRed estado, String descripcion) { }

    public record Clasificacion(boolean esEvento, String codigo, String categoria, int prioridad,
                                EstadoRed estado, boolean reconocido) { }

    private final Map<String, Regla> telemetria = new TreeMap<>();
    private final Map<String, Regla> campo = new LinkedHashMap<>();

    private CatalogoEventos(Properties propiedades) {
        for (String clave : propiedades.stringPropertyNames().stream().sorted().toList()) {
            String[] v = propiedades.getProperty(clave).split("\\|", -1);
            if (v.length != 4) throw new IllegalArgumentException("Regla mal escrita: " + clave);
            Regla regla = new Regla(v[0], Integer.parseInt(v[1]), EstadoRed.valueOf(v[2]), v[3]);
            if (clave.startsWith("telemetria.")) telemetria.put(clave.substring(11), regla);
            else if (clave.startsWith("campo.")) campo.put(clave.substring(6), regla);
            else throw new IllegalArgumentException("Prefijo desconocido: " + clave);
        }
    }

    public static CatalogoEventos cargar() {
        return cargar(Entorno.texto("AMI_CATALOGO_EVENTOS", ""));
    }

    /** @param ruta archivo .properties externo; vacia = el catalogo incluido en el jar */
    public static CatalogoEventos cargar(String ruta) {
        Properties p = new Properties();
        try (var entrada = ruta.isEmpty()
                ? CatalogoEventos.class.getResourceAsStream("/catalogo-eventos.properties")
                : Files.newInputStream(Path.of(ruta))) {
            if (entrada == null) throw new IllegalStateException("No se encontro el catalogo de eventos");
            p.load(new InputStreamReader(entrada, StandardCharsets.UTF_8));
        } catch (IOException e) { throw new IllegalStateException("No se pudo leer el catalogo", e); }
        return new CatalogoEventos(p);
    }

    /** Eventos que llegan en el datagrama. Si dice NORMAL pero la tension se salio del 10 %, igual se marca. */
    public Clasificacion clasificarTelemetria(LecturaR12 lectura) {
        String codigo = lectura.codigoEvento();
        if (codigo.equals("NORMAL")) {
            double nominal = tensionNominal(lectura.voltajeRms());
            if (lectura.voltajeRms() < nominal * 0.9) codigo = "VOLTAGE_DROP";
            else if (lectura.voltajeRms() > nominal * 1.1) codigo = "OVERVOLTAGE";
            else return new Clasificacion(false, codigo, "NINGUNA", 4, EstadoRed.NORMAL, true);
        }
        Regla r = telemetria.get(codigo);
        // un codigo desconocido no se descarta: queda como evento para revision manual
        if (r == null) return new Clasificacion(true, codigo, "SIN_CLASIFICAR", 3, EstadoRed.NORMAL, false);
        return new Clasificacion(true, codigo, r.categoria(), r.prioridad(), r.estado(), true);
    }

    /** Reportes de cuadrilla: solo se aceptan los tipos parametrizados en el menu. */
    public Clasificacion clasificarReporte(String tipo) {
        Regla r = campo.get(tipo);
        if (r == null) throw new IllegalArgumentException("Tipo de reporte no parametrizado: " + tipo);
        return new Clasificacion(true, tipo, r.categoria(), r.prioridad(), r.estado(), true);
    }

    public Map<String, Regla> menuCampo() { return java.util.Collections.unmodifiableMap(campo); }

    /** El piloto mezcla acometidas de 120 V y 208 V. */
    public static double tensionNominal(double voltaje) { return voltaje > 160 ? 208 : 120; }
}
