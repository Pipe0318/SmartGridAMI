package edu.icesi.smartgrid.ami.distribuida.analitica;

import edu.icesi.smartgrid.ami.comun.Entorno;
import edu.icesi.smartgrid.ami.comun.Json;
import edu.icesi.smartgrid.ami.comun.ServidorHttp;
import edu.icesi.smartgrid.ami.comun.ServidorHttp.Peticion;
import edu.icesi.smartgrid.ami.comun.ServidorHttp.Respuesta;
import edu.icesi.smartgrid.ami.comun.TokenSesion;
import edu.icesi.smartgrid.ami.comun.TopologiaRed;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;

/** C9. Consulta de resultados (IConsultaResultadosBalance) por HTTPS/REST para el cliente web. */
public final class C9ConsultaResultados implements IConsultaResultadosBalance, AutoCloseable {
    private static final Set<String> ROLES = Set.of("ADMINISTRADOR", "ANALISTA", "OPERADOR");

    private final ICalculoBalanceEnergetico c8;
    private final Callable<TopologiaRed> topologia;     // IConsultaTopologia (C6)
    private TopologiaRed red;
    private final String secreto = Entorno.texto("AMI_SECRETO", "");
    private ServidorHttp http;

    public C9ConsultaResultados(ICalculoBalanceEnergetico c8, Callable<TopologiaRed> topologia) {
        this.c8 = c8;
        this.topologia = topologia;
    }

    public void iniciar(String host, int puerto) throws IOException {
        http = new ServidorHttp()
                .ruta("GET", "/api/analitica/estado", p -> {
                    exigir(p, ROLES);
                    return Respuesta.json(c8.estadoCalculo());
                })
                .ruta("POST", "/api/analitica/calcular", p -> {
                    exigir(p, Set.of("ADMINISTRADOR", "ANALISTA"));
                    String corrida = c8.iniciarCalculo(p.cuerpo().path("anio").asInt(2025));
                    return Respuesta.json(202, Map.of("corrida", corrida));
                })
                .ruta("GET", "/api/analitica/balances", p -> {
                    exigir(p, ROLES);
                    return Respuesta.json(balances(p.parametro("nivel", "transformador"), p.consulta()));
                })
                .ruta("GET", "/api/analitica/resumen", p -> {
                    exigir(p, ROLES);
                    return Respuesta.json(Json.leer(Files.readString(carpeta().resolve("resumen.json"))));
                })
                .iniciar(host, puerto);
    }

    private void exigir(Peticion p, Set<String> roles) {
        if (secreto.isEmpty()) return;   // modo de pruebas sin autenticacion
        var sesion = TokenSesion.verificar(p.token(), secreto);
        if (!roles.contains(sesion.rol())) throw new ServidorHttp.Prohibido("El rol " + sesion.rol() + " no puede hacer esto");
    }

    private Path carpeta() {
        return c8.ultimosResultados().orElseThrow(() -> new NoSuchElementException("Todavia no hay un calculo terminado"));
    }

    @Override
    public List<Map<String, String>> balances(String nivel, Map<String, String> filtros) throws IOException {
        String archivo = nivel.equals("circuito") ? "balance_circuitos.csv" : "balance_transformadores.csv";
        var zonas = zonas();
        var columnas = Map.of("mes", "mes", "circuito", "circuit_id", "transformador", "transformer_id",
                "clasificacion", "clasificacion");
        var salida = new ArrayList<Map<String, String>>();
        for (var fila : TopologiaRed.filas(carpeta().resolve(archivo))) {
            boolean pasa = filtros.entrySet().stream().allMatch(f -> f.getValue().isEmpty()
                    || !columnas.containsKey(f.getKey())
                    || f.getValue().equals(fila.get(columnas.get(f.getKey()))));
            if (!pasa) continue;
            fila.put("zona", zonas.getOrDefault(fila.get("circuit_id"), ""));
            salida.add(fila);
        }
        return salida;
    }

    /** circuito -> zona, tomado de la topologia; si C6 no responde los balances salen sin la zona. */
    private synchronized Map<String, String> zonas() {
        try {
            if (red == null) red = topologia.call();
            return red.circuitos().stream().collect(Collectors.toMap(TopologiaRed.Circuito::id, TopologiaRed.Circuito::zona));
        } catch (Exception e) {
            return Map.of();
        }
    }

    @Override
    public void close() { if (http != null) http.close(); }
}
