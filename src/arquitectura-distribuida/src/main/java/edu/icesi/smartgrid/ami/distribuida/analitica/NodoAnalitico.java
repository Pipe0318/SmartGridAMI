package edu.icesi.smartgrid.ami.distribuida.analitica;

import com.zeroc.Ice.Util;
import edu.icesi.smartgrid.ami.analitica.anual.Fuente;
import edu.icesi.smartgrid.ami.comun.ClienteRest;
import edu.icesi.smartgrid.ami.comun.Entorno;
import edu.icesi.smartgrid.ami.comun.TokenSesion;
import edu.icesi.smartgrid.ami.comun.TopologiaRed;
import edu.icesi.smartgrid.ami.contratos.IConsultaHistoricaPrx;
import edu.icesi.smartgrid.ami.contratos.ICoordinadorAnaliticoPrx;
import edu.icesi.smartgrid.ami.distribuida.almacenamiento.C4ConsultaHistorica;
import edu.icesi.smartgrid.ami.distribuida.nucleo.NodoIce;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

/** Arranque de los procesos del cluster analitico (y de C4 cuando solo sirve el historico). */
public final class NodoAnalitico {
    private NodoAnalitico() { }

    private static final String C4 = "IConsultaHistorica:tcp -h 127.0.0.1 -p 10020";
    private static final String C8 = "CoordinadorAnalitico:tcp -h 127.0.0.1 -p 10030";

    public static void historico() throws Exception {
        try (var com = NodoIce.iniciar()) {
            var adaptador = NodoIce.adaptador(com, "Historico", "tcp -h 127.0.0.1 -p 10020");
            Path archivo = Path.of(Entorno.obligatorio("AMI_HISTORICO"));
            adaptador.add(new C4ConsultaHistorica(archivo, null), Util.stringToIdentity("IConsultaHistorica"));
            adaptador.activate();
            System.out.println("C4 sirviendo el historico " + archivo);
            Runtime.getRuntime().addShutdownHook(new Thread(com::shutdown));
            com.waitForShutdown();
        }
    }

    public static void coordinador(String[] args) throws Exception {
        var opciones = opciones(args);
        int anio = Integer.parseInt(opciones.getOrDefault("--anio", "2025"));
        Path datos = Path.of(Entorno.texto("AMI_DATOS", "datos"));
        Path salida = Path.of(opciones.getOrDefault("--salida", Entorno.texto("AMI_RESULTADOS", "resultados/distribuida")));
        long porParticion = Long.parseLong(Entorno.texto("AMI_PARTICION_MB", "256")) << 20;
        long hasta = Long.parseLong(opciones.getOrDefault("--hasta-bytes", "0"));
        try (var com = NodoIce.iniciar()) {
            var c4 = IConsultaHistoricaPrx.uncheckedCast(
                    com.stringToProxy(Entorno.texto("AMI_PROXY_HISTORICO", C4)));
            String urlCod = Entorno.texto("AMI_URL_COD", "");
            // IConsultaTopologia la provee C6 (HTTPS/REST); para las corridas sin servidor COD se leen los CSV
            Callable<TopologiaRed> topologia = urlCod.isEmpty()
                    ? () -> TopologiaRed.desdeCsv(datos)
                    : topologiaDeC6(new ClienteRest(urlCod, Entorno.texto("AMI_CA", "")));
            Path referencia = datos.resolve("balance_mensual_referencia.csv");
            var c8 = new C8MotorBalancePerdidas(c4, topologia, salida, referencia, porParticion,
                    Entorno.entero("AMI_PLAZO_PARTICION_S", 900));
            String iniciales = Entorno.texto("AMI_RESULTADOS_INICIALES", "");
            if (!iniciales.isEmpty() && !opciones.containsKey("--una-vez")) c8.resultadosIniciales(Path.of(iniciales));
            var adaptador = NodoIce.adaptador(com, "Analitica", "tcp -h 127.0.0.1 -p 10030");
            adaptador.add(c8, Util.stringToIdentity("CoordinadorAnalitico"));
            adaptador.activate();
            if (opciones.containsKey("--una-vez")) {
                esperarC4(c4);
                c8.iniciar(anio, hasta > 0 ? hasta : Long.MAX_VALUE);
                System.out.println("C8: esperando workers para el anio " + anio);
                c8.esperar().get(12, TimeUnit.HOURS);
                c8.cerrar();
                Thread.sleep(3000);   // para que los workers alcancen a enterarse
            } else {
                try (var api = new C9ConsultaResultados(c8, topologia)) {
                    api.iniciar(Entorno.texto("AMI_HTTP_HOST", "127.0.0.1"), Entorno.entero("AMI_ANALITICA_HTTP", 8090));
                    Runtime.getRuntime().addShutdownHook(new Thread(com::shutdown));
                    com.waitForShutdown();
                }
            }
        }
    }

    private static Callable<TopologiaRed> topologiaDeC6(ClienteRest cod) {
        String secreto = Entorno.obligatorio("AMI_SECRETO");
        return () -> {
            // token de servicio de corta duracion, firmado con el secreto compartido del cluster
            var token = new TokenSesion("analitica", "analitica", "SERVICIO", "", System.currentTimeMillis() / 1000 + 60);
            var r = cod.get("/api/interno/topologia", token.firmar(secreto));
            if (r.codigo() != 200) throw new IllegalStateException("C6 respondio " + r.codigo());
            return TopologiaRed.desdeJson(r.cuerpo());
        };
    }

    private static void esperarC4(IConsultaHistoricaPrx c4) throws InterruptedException {
        for (int i = 0; i < 120; i++) {
            try { c4.ice_ping(); return; }
            catch (com.zeroc.Ice.LocalException e) { Thread.sleep(500); }
        }
        throw new IllegalStateException("C4 no responde");
    }

    public static void worker(String[] args) throws Exception {
        var opciones = opciones(args);
        int anio = Integer.parseInt(opciones.getOrDefault("--anio", "2025"));
        String nombre = opciones.getOrDefault("--nombre", Entorno.texto("HOSTNAME", "worker") + "-" + ProcessHandle.current().pid());
        String local = Entorno.texto("AMI_HISTORICO_LOCAL", "");
        boolean unaVez = opciones.containsKey("--una-vez");
        try (var com = NodoIce.iniciar()) {
            var c8 = ICoordinadorAnaliticoPrx.uncheckedCast(
                    com.stringToProxy(Entorno.texto("AMI_PROXY_COORDINADOR", C8)));
            var c4 = IConsultaHistoricaPrx.uncheckedCast(
                    com.stringToProxy(Entorno.texto("AMI_PROXY_HISTORICO", C4)));
            // por defecto el historico se pide a C4; si el worker comparte disco puede leerlo directo
            Callable<Fuente> fuentes = local.isEmpty() ? () -> new FuenteRemota(c4) : () -> Fuente.archivo(Path.of(local));
            do {
                new WorkerAnalitico(nombre, c8, fuentes, anio).ejecutar(Entorno.entero("AMI_WORKER_HILOS", 1));
                if (!unaVez) Thread.sleep(1000);
            } while (!unaVez);
        }
    }

    static Map<String, String> opciones(String[] args) {
        var mapa = new java.util.HashMap<String, String>();
        for (int i = 0; i < args.length; i++) {
            if (!args[i].startsWith("--")) throw new IllegalArgumentException("Opcion desconocida: " + args[i]);
            boolean conValor = i + 1 < args.length && !args[i + 1].startsWith("--");
            mapa.put(args[i], conValor ? args[++i] : "");
        }
        return mapa;
    }
}
