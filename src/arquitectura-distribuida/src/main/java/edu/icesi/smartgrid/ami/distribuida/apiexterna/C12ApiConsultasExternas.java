package edu.icesi.smartgrid.ami.distribuida.apiexterna;

import edu.icesi.smartgrid.ami.comun.RecursosWeb;
import edu.icesi.smartgrid.ami.comun.ServidorHttp;
import edu.icesi.smartgrid.ami.comun.ServidorHttp.Peticion;
import edu.icesi.smartgrid.ami.comun.ServidorHttp.Respuesta;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;

/**
 * C12. API de consultas externas (R14): IAPIHistorialConsumo e IAPIIndicadoresServicio por REST,
 * versionadas bajo /api/externa/v1. La sesion se valida contra C11 (IValidacionSesion).
 */
public final class C12ApiConsultasExternas implements IAPIHistorialConsumo, IAPIIndicadoresServicio {
    private static final Set<String> VEN_TODO = Set.of("REGULADOR");

    private final IConsultaIndicadoresExternos c13;
    private final IValidacionSesion c11;

    public C12ApiConsultasExternas(IConsultaIndicadoresExternos c13, IValidacionSesion c11) {
        this.c13 = c13;
        this.c11 = c11;
    }

    public void rutas(ServidorHttp http) {
        http.ruta("GET", "/api/externa/v1/indicadores", this::indicadoresServicio)
            .ruta("GET", "/api/externa/v1/consumo/", this::historialConsumo)
            .ruta("GET", "/api/externa/v1/openapi.json", p -> RecursosWeb.servir("/web/api/", "openapi.json"));
    }

    @Override
    public Respuesta indicadoresServicio(Peticion p) throws Exception {
        var s = c11.validar(p.token());
        if (!Set.of("EMPRESA", "REGULADOR", "CIUDADANO").contains(s.rol()))
            throw new ServidorHttp.Prohibido("Este recurso es para ciudadanos, empresas y entes de regulacion");
        return Respuesta.json(Map.of("version", "v1",
                "indicadores", c13.indicadores(p.parametro("zona", ""), p.parametro("mes", ""))));
    }

    @Override
    public Respuesta historialConsumo(Peticion p) throws Exception {
        var s = c11.validar(p.token());
        String medidor = p.resto();
        if (!medidor.matches("[A-Za-z0-9-]{3,32}")) throw new IllegalArgumentException("Medidor invalido");
        // un ciudadano o empresa solo ve sus medidores (alcance); el regulador ve cualquiera
        boolean propio = Arrays.asList(s.alcance().split(";")).contains(medidor);
        if (!(VEN_TODO.contains(s.rol()) || (Set.of("CIUDADANO", "EMPRESA").contains(s.rol()) && propio)))
            throw new ServidorHttp.Prohibido("No tienes acceso al historial de ese medidor");
        return Respuesta.json(c13.historialConsumo(medidor));
    }
}
