package edu.icesi.smartgrid.ami.distribuida.apiexterna;

import edu.icesi.smartgrid.ami.comun.*;
import edu.icesi.smartgrid.ami.comun.ServidorHttp.Respuesta;
import edu.icesi.smartgrid.ami.contratos.IConsultaDatosConsumoPrx;
import edu.icesi.smartgrid.ami.contratos.IConsultaHistoricaPrx;
import edu.icesi.smartgrid.ami.distribuida.nucleo.NodoIce;
import java.util.Map;

/** N9, servidor de APIs externas: C12 y C13. */
public final class NodoApiExterna {
    private NodoApiExterna() { }

    /** IValidacionSesion sobre HTTPS/REST: C11 responde la sesion o 401. */
    static IValidacionSesion validacionPorRest(ClienteRest cod) {
        return token -> {
            if (token.isEmpty()) throw new SecurityException("Falta el token de sesion");
            var r = cod.get("/api/auth/yo", token);
            if (r.codigo() == 401) throw new SecurityException("La sesion no es valida");
            if (r.codigo() != 200) throw new IllegalStateException("No se pudo validar la sesion");
            return Json.MAPPER.readValue(r.cuerpo(), TokenSesion.class);
        };
    }

    public static void arrancar() throws Exception {
        String c4 = Entorno.texto("AMI_C4", "tcp -h 127.0.0.1 -p 10020");
        var cod = new ClienteRest(Entorno.texto("AMI_URL_COD", "http://127.0.0.1:8080"), Entorno.texto("AMI_CA", ""));
        try (var com = NodoIce.iniciar(); var http = new ServidorHttp()) {
            var c13 = new C13GestorIndicadoresHistoricos(
                    IConsultaDatosConsumoPrx.uncheckedCast(com.stringToProxy("IConsultaDatosConsumo:" + c4)),
                    IConsultaHistoricaPrx.uncheckedCast(com.stringToProxy("IConsultaHistorica:" + c4)));
            new C12ApiConsultasExternas(c13, validacionPorRest(cod)).rutas(http);
            http.ruta("GET", "/salud", p -> Respuesta.json(Map.of("nodo", "api-externa")))
                    .iniciar(Entorno.texto("AMI_HTTP_HOST", "127.0.0.1"), Entorno.entero("AMI_HTTP_PORT", 8095));
            System.out.println("API de consultas externas lista");
            Runtime.getRuntime().addShutdownHook(new Thread(com::shutdown));
            com.waitForShutdown();
        }
    }
}
