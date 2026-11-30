package edu.icesi.smartgrid.ami.simulador;

import edu.icesi.smartgrid.ami.comun.LecturaR12;
import edu.icesi.smartgrid.ami.comun.TopologiaRed;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Un medidor inteligente o macromedidor simulado: lleva su reloj y su contador acumulado. */
public final class Dispositivo {
    public enum Tipo { SMART_METER, MACRO_METER }

    public final String id;
    public final String transformadorId;
    public final Tipo tipo;
    private final double nominalV;
    private final double potenciaBaseKw;
    private final Random azar;
    private LocalDateTime reloj;
    private double contadorKwh;

    Dispositivo(String id, String transformadorId, Tipo tipo, double nominalV, double potenciaBaseKw, long semilla,
            LocalDateTime inicio) {
        this.id = id;
        this.transformadorId = transformadorId;
        this.tipo = tipo;
        this.nominalV = nominalV;
        this.potenciaBaseKw = potenciaBaseKw;
        this.azar = new Random(semilla ^ id.hashCode());
        this.reloj = inicio;
        this.contadorKwh = 1000 + azar.nextInt(5000);
    }

    /** Todos los dispositivos de la topologia del piloto, con consumos segun el tipo de usuario. */
    public static List<Dispositivo> deTopologia(TopologiaRed red, long semilla, LocalDateTime inicio) {
        var lista = new ArrayList<Dispositivo>();
        for (var m : red.medidores()) {
            boolean grande = m.tipoUsuario().equals("Industrial");
            double base = grande ? 25 : m.tipoUsuario().equals("Comercial") ? 6 : 1.4;
            lista.add(new Dispositivo(m.id(), m.transformadorId(), Tipo.SMART_METER, grande ? 208 : 120, base, semilla, inicio));
        }
        for (var t : red.transformadores())
            lista.add(new Dispositivo(t.macromedidorId(), t.id(), Tipo.MACRO_METER, 120, t.capacidadKva() * 0.35,
                    semilla, inicio));
        return lista;
    }

    /**
     * Siguiente lectura, 30 segundos despues de la anterior.
     *
     * @param evento NORMAL o uno de los criticos: VOLTAGE_SAG, OVERLOAD, LAST_GASP, TAMPER
     */
    public synchronized LecturaR12 siguiente(String evento) {
        reloj = reloj.plusSeconds(30);
        double voltaje = nominalV * (1 + azar.nextGaussian() * 0.008);
        double potencia = Math.max(0.05, potenciaBaseKw * (1 + azar.nextGaussian() * 0.12));
        switch (evento) {
            case "VOLTAGE_SAG" -> voltaje = nominalV * 0.82;
            case "OVERLOAD" -> potencia = potenciaBaseKw * 2.4;
            case "LAST_GASP" -> {
                voltaje = nominalV * 0.1;
                potencia = 0;
            }
            default -> { }
        }
        contadorKwh += potencia * 30 / 3600;
        return new LecturaR12(id, transformadorId, reloj, Math.round(voltaje * 10) / 10.0,
                Math.round(potencia * 1000) / 1000.0, Math.round(contadorKwh * 100) / 100.0, evento);
    }
}
