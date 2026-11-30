package edu.icesi.smartgrid.ami.monolito;

import com.zeroc.Ice.Current;
import com.zeroc.Ice.InitializationData;
import com.zeroc.Ice.Util;
import edu.icesi.smartgrid.ami.comun.*;
import edu.icesi.smartgrid.ami.comun.ServidorHttp.Respuesta;
import edu.icesi.smartgrid.ami.contratos.*;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Linea base: un unico proceso que recibe, decodifica, clasifica y persiste de forma directa y
 * sincrona en el mismo hilo que atiende la peticion. Sin colas, sin reparto de carga, sin replicas.
 */
public final class ServidorMonolitico implements IRecepcionDatagramas, AutoCloseable {
    private final CatalogoEventos catalogo = CatalogoEventos.cargar();
    private final ThreadLocal<RepositorioAmi> repositorios;
    private final ConcurrentLinkedQueue<RepositorioAmi> abiertos = new ConcurrentLinkedQueue<>();
    /** conexiones aparte para la consola y los reportes HTTP, que llegan en hilos de vida corta */
    private final BlockingQueue<RepositorioAmi> paraHttp = new ArrayBlockingQueue<>(4);
    private final AtomicLong recibidos = new AtomicLong();

    public ServidorMonolitico(BaseDatos base, TopologiaRed red) throws java.sql.SQLException {
        var dispositivos = red.dispositivos();
        this.repositorios = ThreadLocal.withInitial(() -> {
            try {
                var repo = new RepositorioAmi(base, dispositivos);
                abiertos.add(repo);
                return repo;
            } catch (java.sql.SQLException e) { throw new IllegalStateException("Base no disponible", e); }
        });
        while (paraHttp.remainingCapacity() > 0) {
            var repo = new RepositorioAmi(base, dispositivos);
            abiertos.add(repo);
            paraHttp.add(repo);
        }
    }

    @FunctionalInterface private interface Uso<T> { T con(RepositorioAmi repo) throws Exception; }

    private <T> T conConexionHttp(Uso<T> uso) throws Exception {
        var repo = paraHttp.poll(10, TimeUnit.SECONDS);
        if (repo == null) throw new IllegalStateException("Monolito ocupado");
        try { return uso.con(repo); }
        finally { paraHttp.add(repo); }
    }

    @Override
    public CompletionStage<Acuse> recibirAsync(Datagrama d, Current actual) throws ServicioNoDisponible {
        recibidos.incrementAndGet();
        RepositorioAmi.Registro registro;
        try {
            var lectura = DecodificadorR12.decodificar(d.trama);
            registro = new RepositorioAmi.Registro(DecodificadorR12.identificador(d.idMensaje, "idMensaje"), d.origen,
                    lectura, catalogo.clasificarTelemetria(lectura));
        } catch (IllegalArgumentException e) {
            return CompletableFuture.completedFuture(new Acuse(d.idMensaje, RepositorioAmi.RECHAZADO, e.getMessage()));
        }
        try {
            var r = repositorios.get().guardar(List.of(registro), false).getFirst();
            return CompletableFuture.completedFuture(new Acuse(r.idMensaje(), r.estado(), r.detalle()));
        } catch (java.sql.SQLException | IllegalStateException e) {
            throw new ServicioNoDisponible("No se pudo persistir");
        }
    }

    @Override
    public String estadoNodo(Current actual) {
        return Json.escribir(Map.of("nodo", "monolito", "recibidos", recibidos.get()));
    }

    private Respuesta reportar(ServidorHttp.Peticion p) throws Exception {
        var reporte = ReporteJson.leer(p.cuerpo(), p.cuerpo().path("tecnicoId").asText("CUAD-00"));
        var clasificacion = catalogo.clasificarReporte(reporte.tipo());
        var r = conConexionHttp(repo -> repo.guardarReporte(reporte, clasificacion, false));
        return Respuesta.json(r.estado().equals(RepositorioAmi.RECHAZADO) ? 422 : 201, r);
    }

    private Respuesta consultar(String sql) throws Exception {
        return Respuesta.json(conConexionHttp(repo -> repo.consultar(db -> Sql.mapas(db, sql))));
    }

    @Override
    public void close() { abiertos.forEach(RepositorioAmi::close); }

    public static void arrancar() throws Exception {
        var base = BaseDatos.desdeEntorno();
        base.migrar();
        base.cargarTopologia(TopologiaRed.desdeCsv(Path.of(Entorno.texto("AMI_DATOS", "datos"))));
        var red = base.leerTopologia();

        var propiedades = Util.createProperties();
        propiedades.setProperty("Ice.ThreadPool.Server.Size", Entorno.texto("AMI_MONOLITO_HILOS", "8"));
        propiedades.setProperty("Ice.ThreadPool.Server.SizeMax", Entorno.texto("AMI_MONOLITO_HILOS", "8"));
        var datos = new InitializationData();
        datos.properties = propiedades;
        try (var com = Util.initialize(datos); var servidor = new ServidorMonolitico(base, red);
             var http = new ServidorHttp()) {
            var adaptador = com.createObjectAdapterWithEndpoints("Monolito",
                    Entorno.texto("AMI_MONOLITO_ENDPOINTS", "tcp -h 127.0.0.1 -p 10100"));
            adaptador.add(servidor, Util.stringToIdentity("IRecepcionDatagramas"));
            adaptador.activate();
            http.ruta("POST", "/api/campo/reportes", servidor::reportar)
                    .ruta("GET", "/api/estado", p -> servidor.consultar(
                            "SELECT transformador_id, count(*) AS medidores, "
                                    + "count(*) FILTER (WHERE estado_red <> 'NORMAL') AS con_alerta, max(fecha_hora)::text AS ultima "
                                    + "FROM rel.ultimo_estado GROUP BY transformador_id ORDER BY con_alerta DESC, transformador_id"))
                    .ruta("GET", "/api/eventos", p -> servidor.consultar(
                            "SELECT id_mensaje, activo_id, transformador_id, codigo, categoria, prioridad, fecha_hora::text AS fecha_hora "
                                    + "FROM ev.eventos ORDER BY registrado DESC LIMIT 50"))
                    .ruta("GET", "/", p -> new Respuesta(200, "text/html; charset=utf-8",
                            ServidorMonolitico.class.getResourceAsStream("/consola.html").readAllBytes()))
                    .iniciar(Entorno.texto("AMI_HTTP_HOST", "127.0.0.1"), Entorno.entero("AMI_HTTP_PORT", 8100));
            System.out.println("Monolito listo (Ice " + adaptador.getEndpoints()[0] + ")");
            Runtime.getRuntime().addShutdownHook(new Thread(com::shutdown));
            com.waitForShutdown();
        }
    }
}
