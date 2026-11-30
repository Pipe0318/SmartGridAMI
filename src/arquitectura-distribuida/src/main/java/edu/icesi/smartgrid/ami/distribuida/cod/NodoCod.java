package edu.icesi.smartgrid.ami.distribuida.cod;

import edu.icesi.smartgrid.ami.comun.*;
import edu.icesi.smartgrid.ami.comun.ServidorHttp.Peticion;
import edu.icesi.smartgrid.ami.comun.ServidorHttp.Respuesta;
import edu.icesi.smartgrid.ami.contratos.IConsultaEstadoEventosPrx;
import edu.icesi.smartgrid.ami.contratos.IConsultaUltimoEstadoPrx;
import edu.icesi.smartgrid.ami.distribuida.nucleo.NodoIce;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** N7, servidor de aplicaciones COD: C5, C6, C7, C10, C11 y el consumidor confiable de eventos. */
public final class NodoCod {
    private NodoCod() { }

    public static void arrancar() throws Exception {
        var base = BaseDatos.desdeEntorno();
        base.migrar();
        var red = base.leerTopologia();
        if (red.transformadores().isEmpty())
            throw new IllegalStateException("La base no tiene topologia: correr primero el rol 'inicializar'");
        String secreto = Entorno.obligatorio("AMI_SECRETO");

        try (var com = NodoIce.iniciar()) {
            var ultimoEstado = IConsultaUltimoEstadoPrx.uncheckedCast(com.stringToProxy(
                    "IConsultaUltimoEstado:" + Entorno.texto("AMI_C4", "tcp -h 127.0.0.1 -p 10020")));
            // IConsultaEstadoEventos la provee C3 en cualquiera de las replicas: Ice elige otra si una no responde
            var eventos = IConsultaEstadoEventosPrx.uncheckedCast(com.stringToProxy(
                    "IConsultaEstadoEventos:" + Entorno.texto("AMI_C3",
                            "tcp -h 127.0.0.1 -p 10001:tcp -h 127.0.0.1 -p 10002")))
                    .ice_invocationTimeout(3000);

            var c10 = new C10GestorUsuariosRoles(base);
            var c11 = new C11AutenticacionSesiones(base, c10, c10, secreto);
            c10.conectar(c11);
            var c6 = new C6GestorTopologia(red, ultimoEstado);
            var c5 = new C5GestorAsignaciones(base, c6, c10, c11);
            c6.conectar(c5);
            var c7 = new C7MonitorGeorreferenciado(c6, c5, ultimoEstado, eventos);

            try (var consumidor = new ConsumidorConfiableEventos(base, c7, c7::resincronizar);
                 var http = new ServidorHttp()) {
                var canal = new CanalActualizacionesMapa(new InetSocketAddress(Entorno.texto("AMI_HTTP_HOST", "127.0.0.1"),
                        Entorno.entero("AMI_WS_PORT", 8081)), c7, c11, c5);
                canal.start();
                for (int i = 0; i < 30 && !c7.resincronizar(); i++) Thread.sleep(1000);
                consumidor.iniciar();

                rutas(http, c5, c6, c7, c10, c11);
                // IConsultaTopologia para el cluster analitico
                http.ruta("GET", "/api/interno/topologia", p -> {
                    if (!TokenSesion.verificar(p.token(), secreto).rol().equals("SERVICIO"))
                        throw new ServidorHttp.Prohibido("Recurso interno");
                    return Respuesta.json(c6.red());
                });
                http.ruta("GET", "/salud", p -> Respuesta.json(Map.of("nodo", "cod", "consumidor", consumidor.estado(),
                                "observadores", c7.observadores(), "notificaciones", c7.notificaciones(),
                                "clientesLentos", canal.cerradosPorLentos())))
                        .ruta("GET", "/", p -> RecursosWeb.servir("/web/cod/", p.resto()))
                        .iniciar(Entorno.texto("AMI_HTTP_HOST", "127.0.0.1"), Entorno.entero("AMI_HTTP_PORT", 8080));
                System.out.println("Servidor COD listo");
                Runtime.getRuntime().addShutdownHook(new Thread(com::shutdown));
                com.waitForShutdown();
                canal.stop(1000);
            }
        }
    }

    private static String texto(Peticion p, String campo) { return p.cuerpo().path(campo).asText(""); }

    static void rutas(ServidorHttp http, C5GestorAsignaciones c5, C6GestorTopologia c6,
            C7MonitorGeorreferenciado c7, C10GestorUsuariosRoles c10, C11AutenticacionSesiones c11) {
        var ok = Map.of("ok", true);
        // IAutenticacionSesiones
        http.ruta("POST", "/api/auth/login", p -> Respuesta.json(c11.iniciarSesion(texto(p, "usuario"), texto(p, "clave"))))
            .ruta("POST", "/api/auth/logout", p -> {
                c11.cerrarSesion(p.token());
                return Respuesta.json(ok);
            })
            .ruta("GET", "/api/auth/yo", p -> Respuesta.json(c11.validarSesion(p.token())))
            // IMapaEstadoRed, IVisualizacionZonasOperador, IConsultaJerarquiaRed
            .ruta("GET", "/api/cod/mapa", p -> {
                var sesion = c11.validarSesion(p.token());
                return Respuesta.json(c7.mapa(c5.transformadoresVisibles(sesion)));
            })
            .ruta("GET", "/api/cod/transformadores/", p -> Respuesta.json(
                    c7.detalleTransformador(c11.validarSesion(p.token()), p.resto())))
            .ruta("GET", "/api/cod/jerarquia", p -> Respuesta.json(c6.jerarquia(c11.validarSesion(p.token()))))
            .ruta("GET", "/api/cod/eventos", p -> {
                var sesion = c11.validarSesion(p.token());
                return Respuesta.json(c7.eventosRecientes(c5.transformadoresVisibles(sesion),
                        Math.max(1, Math.min(200, Integer.parseInt(p.parametro("limite", "50"))))));
            })
            // IAsignacionZonasCircuitos, IConsultaAsignaciones
            .ruta("GET", "/api/cod/asignaciones", p -> {
                var sesion = c11.validarSesion(p.token());
                boolean todas = c10.tienePermiso(sesion.rol(), "asignaciones.gestionar");
                var opciones = Map.of(
                        "circuitos", c6.red().circuitos().stream().map(TopologiaRed.Circuito::id).toList(),
                        "zonas", c6.red().circuitos().stream().map(TopologiaRed.Circuito::zona).distinct().toList());
                return Respuesta.json(Map.of("asignaciones", c5.asignaciones(todas ? "" : sesion.usuario()),
                        "opciones", opciones));
            })
            .ruta("POST", "/api/cod/asignaciones", p -> {
                c5.asignar(p.token(), texto(p, "operador"), texto(p, "tipo"), texto(p, "valor"));
                return Respuesta.json(201, ok);
            })
            .ruta("DELETE", "/api/cod/asignaciones", p -> {
                c5.retirar(p.token(), p.parametro("operador", ""), p.parametro("tipo", ""), p.parametro("valor", ""));
                return Respuesta.json(ok);
            })
            // IGestionUsuariosRoles
            .ruta("GET", "/api/cod/usuarios", p -> Respuesta.json(c10.usuarios(p.token())))
            .ruta("POST", "/api/cod/usuarios", p -> {
                c10.guardarUsuario(p.token(), texto(p, "usuario"), texto(p, "nombre"), texto(p, "rol"),
                        texto(p, "alcance"), texto(p, "clave"));
                return Respuesta.json(201, ok);
            })
            .ruta("DELETE", "/api/cod/usuarios/", p -> {
                c10.desactivarUsuario(p.token(), p.resto());
                return Respuesta.json(ok);
            })
            .ruta("GET", "/api/cod/roles", p -> Respuesta.json(c10.roles(p.token())))
            .ruta("POST", "/api/cod/roles", p -> {
                List<String> permisos = new ArrayList<>();
                p.cuerpo().path("permisos").forEach(n -> permisos.add(n.asText()));
                c10.definirPermisos(p.token(), texto(p, "rol"), permisos);
                return Respuesta.json(ok);
            });
    }
}
