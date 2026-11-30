package edu.icesi.smartgrid.ami.distribuida.almacenamiento;

import com.zeroc.Ice.Util;
import edu.icesi.smartgrid.ami.comun.*;
import edu.icesi.smartgrid.ami.comun.ServidorHttp.Respuesta;
import edu.icesi.smartgrid.ami.distribuida.nucleo.NodoIce;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** N6, cluster de almacenamiento: entorno "Servicio de persistencia" (C4 + publicador confiable). */
public final class NodoAlmacenamiento {
    private NodoAlmacenamiento() { }

    public static void arrancar() throws Exception {
        var base = BaseDatos.desdeEntorno();
        base.migrar();
        var red = base.leerTopologia();
        if (red.transformadores().isEmpty())
            throw new IllegalStateException("La base no tiene topologia: correr primero el rol 'inicializar'");
        String archivo = Entorno.texto("AMI_HISTORICO", "datos/telemetria_ami_piloto.csv");

        try (var com = NodoIce.iniciar();
             var c4 = new C4MotorPersistencia(base, red, Entorno.entero("AMI_C4_ESCRITORES", 4),
                     Entorno.entero("AMI_C4_COLA", 2000));
             var publicador = new PublicadorConfiableEventos(new RepositorioAmi(base, red.dispositivos()));
             var salud = new ServidorHttp()) {
            var adaptador = NodoIce.adaptador(com, "Almacenamiento", "tcp -h 127.0.0.1 -p 10020");
            adaptador.add(c4.almacenamientoTelemetria(), Util.stringToIdentity("IAlmacenamientoTelemetria"));
            adaptador.add(c4.almacenamientoEventos(), Util.stringToIdentity("IAlmacenamientoEventos"));
            adaptador.add(c4.consultaUltimoEstado(), Util.stringToIdentity("IConsultaUltimoEstado"));
            adaptador.add(c4.consultaDatosConsumo(), Util.stringToIdentity("IConsultaDatosConsumo"));
            adaptador.add(new C4ConsultaHistorica(Path.of(archivo), c4::lecturasRecientes),
                    Util.stringToIdentity("IConsultaHistorica"));
            publicador.iniciar();
            salud.ruta("GET", "/salud", p -> Respuesta.json(Map.of("nodo", "almacenamiento",
                            "c4", Json.leer(c4.estado()), "eventosPublicados", publicador.publicados(),
                            "brokerConectado", publicador.conectado(),
                            "historicoDisponible", Files.isReadable(Path.of(archivo)))))
                    .iniciar(Entorno.texto("AMI_HTTP_HOST", "127.0.0.1"), Entorno.entero("AMI_HTTP_PORT", 8092));
            adaptador.activate();
            System.out.println("C4 listo");
            Runtime.getRuntime().addShutdownHook(new Thread(com::shutdown));
            com.waitForShutdown();
        }
    }
}
