package edu.icesi.smartgrid.ami.distribuida.ingesta;

import com.zeroc.Ice.Current;
import com.zeroc.Ice.Util;
import edu.icesi.smartgrid.ami.comun.*;
import edu.icesi.smartgrid.ami.comun.ServidorHttp.Respuesta;
import edu.icesi.smartgrid.ami.contratos.*;
import edu.icesi.smartgrid.ami.distribuida.nucleo.NodoIce;
import java.util.concurrent.CompletableFuture;

/** N5, cluster de ingesta: un entorno de ejecucion "Worker AMI" (C1, C2, C3, cola e hilos). */
public final class NodoWorkerAmi {
    private NodoWorkerAmi() { }

    public static void arrancar() throws Exception {
        String nombre = Entorno.texto("AMI_NOMBRE", "worker-ami-1");
        String almacenamiento = Entorno.texto("AMI_C4", "tcp -h 127.0.0.1 -p 10020");
        String secreto = Entorno.obligatorio("AMI_SECRETO");
        try (var com = NodoIce.iniciar()) {
            var telemetria = IAlmacenamientoTelemetriaPrx.uncheckedCast(
                    com.stringToProxy("IAlmacenamientoTelemetria:" + almacenamiento));
            var eventos = IAlmacenamientoEventosPrx.uncheckedCast(
                    com.stringToProxy("IAlmacenamientoEventos:" + almacenamiento));
            var c2 = new C2DecodificadorAmi(telemetria);
            var c3 = new C3GestorEventos(eventos);
            var cola = new ColaTareasAmi(Entorno.entero("AMI_COLA_CAPACIDAD", 5000));
            var c1 = new C1ReceptorTelemetria(nombre, c2, c3, telemetria, cola);
            try (var gestor = new GestorHilosProcesamiento(Entorno.entero("AMI_WORKER_HILOS", 4), cola, c1::procesar);
                 var http = new ServidorHttp()) {
                var adaptador = NodoIce.adaptador(com, "Worker", "tcp -h 127.0.0.1 -p 10001");
                adaptador.add(c1, Util.stringToIdentity("IRecepcionDatagramas"));
                adaptador.add(c3.consultaEstadoEventos(), Util.stringToIdentity("IConsultaEstadoEventos"));
                adaptador.add(new IIngresoReportesCampo() {
                    @Override
                    public CompletableFuture<Acuse> reportarAsync(ReporteCampo r, Current actual) throws ServicioNoDisponible {
                        var reporte = new RepositorioAmi.Reporte(r.idMensaje, r.tecnicoId, r.transformadorId, r.medidorId,
                                r.tipoEvento, DecodificadorR12.fecha(r.fechaHora), r.observacion);
                        return CompletableFuture.completedFuture(c1.reportar(reporte));
                    }
                }, Util.stringToIdentity("IIngresoReportesCampo"));

                // HTTPS/REST para la terminal de cuadrilla (C15)
                http.ruta("GET", "/api/campo/menu", p -> {
                            cuadrilla(p.token(), secreto);
                            return Respuesta.json(c3.menuCampo());
                        })
                        .ruta("POST", "/api/campo/reportes", p -> {
                            var sesion = cuadrilla(p.token(), secreto);
                            var reporte = ReporteJson.leer(p.cuerpo(), sesion.usuario());
                            var acuse = c1.reportar(reporte);
                            return Respuesta.json(acuse.estado.equals(RepositorioAmi.RECHAZADO) ? 422 : 201,
                                    java.util.Map.of("idMensaje", acuse.idMensaje, "estado", acuse.estado,
                                            "detalle", acuse.detalle, "atendidoPor", nombre));
                        })
                        .ruta("GET", "/salud", p -> Respuesta.json(Json.leer(c1.estadoNodo(null))))
                        .ruta("GET", "/campo/", p -> RecursosWeb.servir("/web/campo/", p.resto()))
                        .iniciar(Entorno.texto("AMI_HTTP_HOST", "127.0.0.1"), Entorno.entero("AMI_HTTP_PORT", 8091));
                adaptador.activate();
                System.out.println(nombre + " listo");
                Runtime.getRuntime().addShutdownHook(new Thread(com::shutdown));
                com.waitForShutdown();
            }
        }
    }

    /** La firma del token la puso C11; aqui solo se verifica (no se vuelve a consultar). */
    private static TokenSesion cuadrilla(String token, String secreto) {
        var sesion = TokenSesion.verificar(token, secreto);
        if (!sesion.rol().equals("CUADRILLA")) throw new ServidorHttp.Prohibido("Solo personal de cuadrilla puede reportar");
        return sesion;
    }
}
