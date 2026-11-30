package edu.icesi.smartgrid.ami.simulador;

import com.zeroc.Ice.InitializationData;
import com.zeroc.Ice.Util;
import edu.icesi.smartgrid.ami.comun.Entorno;
import edu.icesi.smartgrid.ami.comun.Json;
import edu.icesi.smartgrid.ami.comun.TopologiaRed;
import edu.icesi.smartgrid.ami.contratos.IRecepcionDatagramasPrx;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Simulador concurrente de dispositivos AMI (medidores, macromedidores y terminales de campo). */
public final class Main {
    private Main() { }

    private static final String AYUDA = """
            Uso: java -jar simulador-ami.jar [opciones]
              --destino "tcp -h 127.0.0.1 -p 10000"  gateway de la distribuida (10100 = monolito)
              --datos datos            carpeta con circuitos/transformadores/medidores.csv
              --segundos 30            duracion de la emision
              --mensajes 0             o una rafaga de tamano fijo
              --tasa 0                 datagramas por segundo (0 = lo mas rapido posible)
              --en-vuelo 500           datagramas sin responder permitidos
              --criticos 0.01          fraccion con VOLTAGE_SAG, OVERLOAD, LAST_GASP o TAMPER
              --reintentos 5           reintentos por datagrama
              --corrida nombre         prefijo de los id de mensaje
              --operadores 0           operadores del COD escuchando el mapa (requiere --cod y --ws)
              --cod http://127.0.0.1:8080   --ws ws://127.0.0.1:8081/ws
              --sondeo http://127.0.0.1:8100   los operadores consultan al monolito en vez de usar WebSocket
              --terminales 0           terminales de campo (requiere --campo)
              --campo http://127.0.0.1:8091
              --salida metricas.json
            La clave de los usuarios de demostracion se lee de AMI_CLAVE_DEMO.""";

    public static void main(String[] args) throws Exception {
        var o = new HashMap<String, String>();
        for (int i = 0; i < args.length; i += 2) {
            if (!args[i].startsWith("--") || i + 1 >= args.length) {
                System.out.println(AYUDA);
                return;
            }
            o.put(args[i].substring(2), args[i + 1]);
        }
        var red = TopologiaRed.desdeCsv(Path.of(o.getOrDefault("datos", "datos")));
        String corrida = o.getOrDefault("corrida", "sim-" + System.currentTimeMillis());
        var config = new GeneradorCarga.Configuracion(corrida, entero(o, "segundos", entero(o, "mensajes", 0) > 0 ? 0 : 30),
                entero(o, "mensajes", 0), entero(o, "tasa", 0), entero(o, "en-vuelo", 500),
                Double.parseDouble(o.getOrDefault("criticos", "0.01")), entero(o, "reintentos", 5),
                entero(o, "espera-reintento", 200));
        // cada corrida usa un reloj simulado distinto para que sus lecturas queden como las mas recientes
        var inicio = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        var dispositivos = Dispositivo.deTopologia(red, corrida.hashCode(), inicio);

        var propiedades = Util.createProperties();
        propiedades.setProperty("Ice.ThreadPool.Client.Size", "4");
        propiedades.setProperty("Ice.ThreadPool.Client.SizeMax", "16");
        propiedades.setProperty("Ice.RetryIntervals", "-1");   // los reintentos los cuenta el simulador
        propiedades.setProperty("Ice.Default.InvocationTimeout", o.getOrDefault("timeout", "20000"));
        propiedades.setProperty("Ice.ACM.Client.Heartbeat", "3");
        var datosIce = new InitializationData();
        datosIce.properties = propiedades;

        var informe = new LinkedHashMap<String, Object>();
        try (var com = Util.initialize(datosIce)) {
            String endpoint = o.getOrDefault("destino", "tcp -h 127.0.0.1 -p 10000");
            var destino = IRecepcionDatagramasPrx.uncheckedCast(com.stringToProxy("IRecepcionDatagramas:" + endpoint));
            destino.ice_ping();
            var generador = new GeneradorCarga(destino, dispositivos, config);
            int operadores = entero(o, "operadores", 0);
            // --sondeo: pantallas que preguntan al monolito; si no, Observer por WebSocket en la distribuida
            String sondeo = o.getOrDefault("sondeo", "");
            var grupo = operadores > 0 && sondeo.isEmpty() ? OperadoresSimulados.conectar(
                    o.getOrDefault("cod", "http://127.0.0.1:8080"), o.getOrDefault("ws", "ws://127.0.0.1:8081/ws"),
                    Entorno.obligatorio("AMI_CLAVE_DEMO"), operadores, generador.envioCriticos) : null;
            var consultores = operadores > 0 && !sondeo.isEmpty()
                    ? OperadoresSondeo.iniciar(sondeo, operadores, generador.envioCriticos) : null;
            System.out.println("Simulando " + dispositivos.size() + " dispositivos contra " + endpoint);
            informe.put("destino", endpoint);
            informe.put("dispositivos", dispositivos.size());
            int terminales = entero(o, "terminales", 0);
            Thread campo = null;
            var resultadoCampo = new Object[1];
            if (terminales > 0) {
                campo = Thread.ofPlatform().start(() -> {
                    try {
                        resultadoCampo[0] = TerminalesCampo.ejecutar(o.getOrDefault("cod", ""),
                                o.getOrDefault("campo", "http://127.0.0.1:8091"),
                                o.containsKey("cod") ? Entorno.obligatorio("AMI_CLAVE_DEMO") : "", terminales,
                                entero(o, "reportes", 5), red, corrida);
                    } catch (Exception e) { resultadoCampo[0] = Map.of("error", String.valueOf(e.getMessage())); }
                });
            }
            informe.putAll(generador.ejecutar());
            if (campo != null) {
                campo.join();
                informe.put("campo", resultadoCampo[0]);
            }
            if (grupo != null) {
                try (grupo) {
                    grupo.esperarSilencio(30);
                    informe.put("operadores", grupo.resumen((Long) informe.get("criticosEnviados")));
                }
            }
            if (consultores != null) {
                try (consultores) {
                    consultores.esperarSilencio(30);
                    informe.put("operadores", consultores.resumen((Long) informe.get("criticosEnviados")));
                }
            }
        }
        var corto = new LinkedHashMap<>(informe);
        corto.remove("confirmadosPorSegundo");
        System.out.println(Json.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(corto));
        String salida = o.get("salida");
        if (salida != null) {
            Path ruta = Path.of(salida).toAbsolutePath();
            Files.createDirectories(ruta.getParent());
            Files.writeString(ruta, Json.escribir(informe), StandardCharsets.UTF_8);
        }
    }

    private static int entero(Map<String, String> o, String clave, int porDefecto) {
        return Integer.parseInt(o.getOrDefault(clave, Integer.toString(porDefecto)));
    }
}
