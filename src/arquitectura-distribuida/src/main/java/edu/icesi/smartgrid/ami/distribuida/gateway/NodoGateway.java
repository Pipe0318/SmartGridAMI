package edu.icesi.smartgrid.ami.distribuida.gateway;

import com.zeroc.Ice.Util;
import edu.icesi.smartgrid.ami.comun.Entorno;
import edu.icesi.smartgrid.ami.comun.Json;
import edu.icesi.smartgrid.ami.comun.ServidorHttp;
import edu.icesi.smartgrid.ami.comun.ServidorHttp.Respuesta;
import edu.icesi.smartgrid.ami.contratos.IRecepcionDatagramasPrx;
import edu.icesi.smartgrid.ami.distribuida.nucleo.NodoIce;
import java.util.Arrays;

/** N4, gateway de comunicacion AMI: punto unico de entrada de los medidores. */
public final class NodoGateway {
    private NodoGateway() { }

    public static void arrancar() throws Exception {
        // lista separada por ';' con los endpoints de cada replica de Worker AMI
        String lista = Entorno.texto("AMI_WORKERS", "tcp -h 127.0.0.1 -p 10001;tcp -h 127.0.0.1 -p 10002");
        try (var com = NodoIce.iniciar()) {
            var workers = Arrays.stream(lista.split(";")).map(String::trim).filter(s -> !s.isEmpty())
                    .map(e -> IRecepcionDatagramasPrx.uncheckedCast(com.stringToProxy("IRecepcionDatagramas:" + e))
                            .ice_connectionId("w-" + e).ice_invocationTimeout(Entorno.entero("AMI_GATEWAY_TIMEOUT_MS", 30000)))
                    .toList();
            try (var gateway = new ServicioGatewayAmi(workers, Entorno.entero("AMI_CHEQUEO_MS", 2000),
                    Entorno.entero("AMI_REINTENTO_MS", 50));
                 var http = new ServidorHttp()) {
                var adaptador = NodoIce.adaptador(com, "Gateway", "tcp -h 127.0.0.1 -p 10000");
                adaptador.add(gateway, Util.stringToIdentity("IRecepcionDatagramas"));
                adaptador.activate();
                http.ruta("GET", "/salud", p -> Respuesta.json(Json.leer(gateway.estadoNodo(null))))
                        .iniciar(Entorno.texto("AMI_HTTP_HOST", "127.0.0.1"), Entorno.entero("AMI_HTTP_PORT", 8093));
                System.out.println("Gateway AMI listo con " + workers.size() + " replicas");
                Runtime.getRuntime().addShutdownHook(new Thread(com::shutdown));
                com.waitForShutdown();
            }
        }
    }
}
