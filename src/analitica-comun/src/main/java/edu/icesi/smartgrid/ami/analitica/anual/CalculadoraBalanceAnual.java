package edu.icesi.smartgrid.ami.analitica.anual;

import edu.icesi.smartgrid.ami.analitica.r7.*;
import edu.icesi.smartgrid.ami.comun.TopologiaRed;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.*;

/**
 * Toma el resumen del historico y arma el balance R7 con las calculadoras del dominio:
 * perdida = energia del macromedidor - suma de los medidores del transformador.
 */
public final class CalculadoraBalanceAnual {
    public static final ZoneId ZONA = ZoneId.of("America/Bogota");
    /** El dataset trae una lectura cada 30 segundos por dispositivo. */
    public static final int SEGUNDOS_ENTRE_LECTURAS = 30;

    /**
     * Politica de clasificacion. Con perdidas tecnicas normales de 3 a 4 %, un 10 % sostenido
     * ya no se explica por la fisica de la red.
     */
    public static R7Policy politica(BigDecimal umbralPct, int mesesSeguidos, BigDecimal coberturaMinima) {
        return new R7Policy(new R7PolicyVersion("r7-umbral-" + umbralPct.toPlainString()), coberturaMinima,
                umbralPct, mesesSeguidos, 2, RoundingMode.HALF_UP);
    }

    public static R7Policy politicaPorDefecto() {
        return politica(new BigDecimal("10"), 2, new BigDecimal("0.95"));
    }

    public static R7Result calcular(TopologiaRed red, ResumenAnual resumen, R7Policy politica) {
        var versionTopologia = new TopologyVersion("topologia-piloto");
        var versionDatos = new DataVersion("historico-" + resumen.anio);
        var versionNormalizacion = new NormalizationPolicyVersion("contador-acumulado-v1");
        Instant desde = Instant.parse("2000-01-01T00:00:00Z");

        var circuitos = red.circuitos().stream().map(c -> new Circuit(new CircuitId(c.id()))).toList();
        var transformadores = red.transformadores().stream()
                .map(t -> new Transformer(new TransformerId(t.id()), new CircuitId(t.circuitoId()))).toList();
        var macros = red.transformadores().stream().map(t -> new MacroMeter(new MeterId(t.macromedidorId()))).toList();
        var medidores = red.medidores().stream()
                .map(m -> SmartMeter.withUnknownProfile(new MeterId(m.id()))).toList();
        var asociaciones = new ArrayList<TopologyAssociation>();
        for (var t : red.transformadores())
            asociaciones.add(asociacion(t.macromedidorId(), MeterKind.TRANSFORMER_MACRO_METER, t.id(), desde));
        for (var m : red.medidores())
            asociaciones.add(asociacion(m.id(), MeterKind.SMART_METER, m.transformadorId(), desde));
        var foto = new TopologySnapshot(versionTopologia, circuitos, transformadores, macros, medidores, asociaciones);
        var indice = TopologyIndex.forSnapshot(foto);

        var energias = new HashMap<String, MonthlyEnergy>();
        var medidoresDe = new LinkedHashMap<String, List<String>>();
        for (var m : red.medidores())
            medidoresDe.computeIfAbsent(m.transformadorId(), k -> new ArrayList<>()).add(m.id());

        var balances = new ArrayList<TransformerMonthlyBalance>();
        var balancesCircuito = new ArrayList<CircuitMonthlyBalance>();
        var calculoTransformador = new TransformerMonthlyBalanceCalculator();
        var calculoCircuito = new CircuitMonthlyBalanceCalculator();
        for (int numeroMes = 1; numeroMes <= 12; numeroMes++) {
            YearMonth mes = Year.of(resumen.anio).atMonth(numeroMes);
            var entradas = new LinkedHashMap<String, List<TransformerBalanceInput>>();
            for (var t : red.transformadores()) {
                var asociados = medidoresDe.getOrDefault(t.id(), List.of());
                var macro = energia(resumen, mes, t.macromedidorId(), MeterKind.TRANSFORMER_MACRO_METER, t.id(),
                        versionNormalizacion, politica);
                var delMes = new ArrayList<MonthlyEnergy>();
                for (String id : asociados)
                    energia(resumen, mes, id, MeterKind.SMART_METER, t.id(), versionNormalizacion, politica)
                            .ifPresent(delMes::add);
                macro.ifPresent(e -> energias.put(e.deviceId().value() + mes, e));
                delMes.forEach(e -> energias.put(e.deviceId().value() + mes, e));
                var entrada = new TransformerBalanceInput(new TransformerId(t.id()), new CircuitId(t.circuitoId()),
                        mes, asociados.stream().map(MeterId::new).toList(), macro, delMes);
                balances.add(calculoTransformador.calculate(entrada, indice, politica, ZONA,
                        asociados.isEmpty() ? SmartMeterPopulationEvidence.UNCONFIRMED
                                : SmartMeterPopulationEvidence.NOT_APPLICABLE));
                entradas.computeIfAbsent(t.circuitoId(), k -> new ArrayList<>()).add(entrada);
            }
            for (var c : red.circuitos()) {
                var propias = entradas.getOrDefault(c.id(), List.of());
                var entrada = new CircuitBalanceInput(new CircuitId(c.id()), mes,
                        propias.stream().map(TransformerBalanceInput::transformerId).toList(), propias);
                balancesCircuito.add(calculoCircuito.calculate(entrada, indice, politica, ZONA));
            }
        }
        var primero = Year.of(resumen.anio).atMonth(1);
        var ultimo = Year.of(resumen.anio).atMonth(12);
        var pedido = new R7Request(versionDatos, versionTopologia, versionNormalizacion, primero, ultimo, ZONA,
                foto, List.copyOf(energias.values()), politica);
        var sinClasificar = new R7Result(versionDatos, versionTopologia, versionNormalizacion,
                politica.policyVersion(), ZONA, primero, ultimo, balances, balancesCircuito);
        return new EnergyClassificationService().classify(sinClasificar, pedido);
    }

    private static TopologyAssociation asociacion(String medidor, MeterKind tipo, String transformador, Instant desde) {
        return new TopologyAssociation(new AssociationId("a-" + medidor), new MeterId(medidor), tipo,
                new TransformerId(transformador), desde, Optional.empty());
    }

    private static Optional<MonthlyEnergy> energia(ResumenAnual resumen, YearMonth mes, String medidor, MeterKind tipo,
            String transformador, NormalizationPolicyVersion version, R7Policy politica) {
        var e = resumen.porMedidorMes.get(ResumenAnual.clave(medidor, mes.getMonthValue()));
        if (e == null || e.muestras == 0) return Optional.empty();
        BigDecimal esperadas = BigDecimal.valueOf(mes.lengthOfMonth() * 86_400L / SEGUNDOS_ENTRE_LECTURAS);
        BigDecimal cobertura = BigDecimal.valueOf(e.muestras - Math.min(e.muestras, e.desordenadas))
                .divide(esperadas, 6, RoundingMode.DOWN).min(BigDecimal.ONE);
        BigDecimal kwh = BigDecimal.valueOf(e.energiaKwh()).setScale(4, RoundingMode.HALF_UP);
        var banderas = EnumSet.noneOf(QualityFlag.class);
        var calidad = EnergyQualityStatus.VALID;
        if (e.descensos > 0) banderas.add(QualityFlag.COUNTER_RESET_SEGMENTED);
        if (e.desordenadas > 0) banderas.add(QualityFlag.INPUT_REORDERED);
        if (e.transformadorAmbiguo || !e.transformador.equals(transformador)) {
            banderas.add(QualityFlag.TOPOLOGY_CONFLICT);
            calidad = EnergyQualityStatus.INVALID;
        } else if (cobertura.compareTo(politica.minimumCoverageFraction()) < 0) {
            banderas.add(QualityFlag.COVERAGE_INCOMPLETE);
            calidad = EnergyQualityStatus.INCOMPLETE;
        }
        return Optional.of(new MonthlyEnergy(new MeterId(medidor), tipo, version, new AssociationId("a-" + medidor),
                new TransformerId(transformador), mes, kwh, cobertura, calidad, banderas));
    }

    private CalculadoraBalanceAnual() { }
}
