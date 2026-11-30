package edu.icesi.smartgrid.ami.comun;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Topologia circuito -> transformador (con su macromedidor) -> medidores, tal como viene en los CSV. */
public record TopologiaRed(List<Circuito> circuitos, List<Transformador> transformadores, List<Medidor> medidores) {
    public record Circuito(String id, String nombre, String subestacion, String zona, double tensionKv) { }
    public record Transformador(String id, String circuitoId, String macromedidorId, double capacidadKva,
                                double latitud, double longitud, String barrio) { }
    public record Medidor(String id, String transformadorId, String tipoUsuario,
                          double latitud, double longitud, int estrato) { }

    public TopologiaRed {
        circuitos = List.copyOf(circuitos);
        transformadores = List.copyOf(transformadores);
        medidores = List.copyOf(medidores);
        var idsCircuito = circuitos.stream().map(Circuito::id).collect(Collectors.toSet());
        var idsTransformador = transformadores.stream().map(Transformador::id).collect(Collectors.toSet());
        if (idsCircuito.size() != circuitos.size() || idsTransformador.size() != transformadores.size())
            throw new IllegalArgumentException("Hay circuitos o transformadores repetidos");
        for (var t : transformadores)
            if (!idsCircuito.contains(t.circuitoId())) throw new IllegalArgumentException("Transformador sin circuito: " + t.id());
        for (var m : medidores)
            if (!idsTransformador.contains(m.transformadorId())) throw new IllegalArgumentException("Medidor sin transformador: " + m.id());
    }

    /** medidor -> transformador, incluyendo los macromedidores */
    public Map<String, String> dispositivos() {
        var mapa = new LinkedHashMap<String, String>();
        for (var t : transformadores) mapa.put(t.macromedidorId(), t.id());
        for (var m : medidores) mapa.put(m.id(), m.transformadorId());
        return mapa;
    }

    public static TopologiaRed desdeCsv(Path carpeta) throws IOException {
        var circuitos = new ArrayList<Circuito>();
        for (var f : filas(carpeta.resolve("circuitos.csv")))
            circuitos.add(new Circuito(f.get("circuit_id"), f.get("nombre"), f.get("subestacion_id"), f.get("zona"),
                    Double.parseDouble(f.get("tension_nominal_kv"))));
        var transformadores = new ArrayList<Transformador>();
        for (var f : filas(carpeta.resolve("transformadores.csv")))
            transformadores.add(new Transformador(f.get("transformer_id"), f.get("circuit_id"), f.get("macromedidor_id"),
                    Double.parseDouble(f.get("capacidad_kva")), Double.parseDouble(f.get("latitud")),
                    Double.parseDouble(f.get("longitud")), f.get("barrio")));
        var medidores = new ArrayList<Medidor>();
        for (var f : filas(carpeta.resolve("medidores.csv")))
            medidores.add(new Medidor(f.get("meter_id"), f.get("transformer_id"), f.get("tipo_usuario"),
                    Double.parseDouble(f.get("latitud")), Double.parseDouble(f.get("longitud")),
                    Integer.parseInt(f.get("estrato"))));
        return new TopologiaRed(circuitos, transformadores, medidores);
    }

    /** CSV sencillo (admite comillas dobles). Cada fila queda como encabezado -> valor. */
    public static List<Map<String, String>> filas(Path archivo) throws IOException {
        var lineas = Files.readAllLines(archivo, StandardCharsets.UTF_8);
        if (lineas.isEmpty()) throw new IOException("Archivo vacio: " + archivo);
        var encabezado = campos(lineas.getFirst().replace("﻿", ""));
        var resultado = new ArrayList<Map<String, String>>();
        for (int i = 1; i < lineas.size(); i++) {
            if (lineas.get(i).isBlank()) continue;
            var valores = campos(lineas.get(i));
            if (valores.size() != encabezado.size())
                throw new IOException(archivo.getFileName() + " linea " + (i + 1) + " incompleta");
            var fila = new LinkedHashMap<String, String>();
            for (int j = 0; j < valores.size(); j++) fila.put(encabezado.get(j), valores.get(j));
            resultado.add(fila);
        }
        return resultado;
    }

    private static List<String> campos(String linea) {
        var salida = new ArrayList<String>();
        var actual = new StringBuilder();
        boolean comillas = false;
        for (int i = 0; i < linea.length(); i++) {
            char c = linea.charAt(i);
            if (c == '"') {
                if (comillas && i + 1 < linea.length() && linea.charAt(i + 1) == '"') { actual.append('"'); i++; }
                else comillas = !comillas;
            } else if (c == ',' && !comillas) { salida.add(actual.toString().trim()); actual.setLength(0); }
            else actual.append(c);
        }
        salida.add(actual.toString().trim());
        return salida;
    }

    public String aJson() { return Json.escribir(this); }

    public static TopologiaRed desdeJson(String json) {
        try { return Json.MAPPER.readValue(json, TopologiaRed.class); }
        catch (IOException e) { throw new IllegalArgumentException("Topologia invalida", e); }
    }
}
