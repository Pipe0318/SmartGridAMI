# Simulador AMI — Persona 2

Módulo Java 21 para el dominio y la generación sintética de telemetría AMI. Contiene modelos inmutables de circuitos, transformadores, Smart Meters, macromedidores y terminales; `TopologySnapshot` verifica identidades y asociaciones, los generadores T10/T11 producen secuencias perezosas y `SimulationRunner` las ejecuta con workers y pendientes acotados. El runner T14, el entrypoint `SimulationMain` y el adaptador cliente Ice provisional permiten corridas locales o contra proxies configurados. La persistencia y los receptores pertenecen a P3/P4.

## Estado del contrato

R12 requiere los siete campos lógicos descritos en F9. `TelemetryReading` es la proyección Java local de esos datos. La propuesta Slice `P2-CONTRACT-01 v0.1` se genera desde las fuentes principales y forma parte del JAR para permitir que un consumidor compatible compile; continúa siendo provisional y no aprobada por el equipo. Los códigos de evento y reportes son configurables y no se validan contra un catálogo oficial. Zona y unidades wire siguen pendientes de confirmación. Los reportes de terminal no incorporan voltaje, potencia ni kWh.

La cota de 128 puntos de código de `EntityId` se toma de la propuesta local de validación y se marca provisional. Los IDs conservan mayúsculas/minúsculas y texto original; su unicidad se valida dentro de cada tipo de entidad. No se normalizan ni se suponen namespaces globales.

## Estructura

- `domain`: `EntityId`, `Circuit`, `Transformer`, `SmartMeter`, `MacroMeter` y `FieldTerminal`.
- `topology`: `TopologySnapshot`, con índices inmutables ordenados por ID, validación de referencias circuito→transformador→medidor y verificación de asociación R12.
- `generation`: `TelemetryGenerator` y `TelemetryReading`; secuencias perezosas con semilla estable por dispositivo/muestra y perfil de medición suministrado por el caller.
- `scenario`: `CriticalTelemetryScenario` y `CriticalScenarioPlan` definen eventos por ordinal de muestra; `ScenarioTelemetryGenerator` aplica mediciones configuradas y `FieldReportGenerator` construye reportes separados desde terminales validados.
- `execution`: `SimulationRunner` consume iteradores de dispositivos secuencialmente por stream y usa una cantidad fija de workers y una cola acotada. T14 añade `SimulationRunConfiguration`, `SimulationRunExecutor` y `RunManifest` para orquestar una corrida local sin reemplazar las factories T10/T11.
- `transport`: `TransportAdapter`, `TransportEnvelope`, `TransportEmissionHandler`, `TransportResult`, `IceClientConfiguration`, `BoundedAttemptRegistry`, métricas, inyección de fallos y los adaptadores local/Ice provisional separan transporte de generación/ejecución; los registros tienen cotas explícitas. Las pruebas de contrato usan receptor loopback, no receptores P3/P4.

Cada secuencia recibe semilla, inicio, zona, cadencia, cantidad de muestras, energía inicial, código de evento y una función de perfil. Las categorías `RESIDENTIAL`, `COMMERCIAL` e `INDUSTRIAL` son etiquetas; P2 no incorpora curvas ni valores por defecto. La entrada de perfil entrega voltaje y potencia en kW como interpretación provisional local; la energía avanza integrando la potencia previa por la duración del intervalo (`P_kW × horas`, retención de orden cero). El signo de potencia y el significado de energía acumulada requieren confirmación antes de usar estos datos como R12 productivo.

El inventario y generación trabajan por dispositivo y no fijan tamaño de corrida. La escala conceptual de 800.000–2.000.000 de Smart Meters es contexto; la cadencia fuente es 30 o 60 segundos. Otras cadencias enteras en segundos son desviaciones experimentales que deben declararse; subsegundos se rechazan porque el timestamp R12 solo conserva segundos. T11 permite programar por ordinal VOLTAGE_DROP, OVERLOAD, TAMPER, OVERVOLTAGE y LAST_GASP con códigos/umbrales explícitos del caller. Last Gasp exige índice de recuperación y potencia durante la interrupción; se omiten las lecturas intermedias y se integra esa potencia configurada para no inventar energía. T12 no crea un hilo por dispositivo ni materializa la corrida completa: el caller entrega iteradores de dispositivos de forma perezosa.

## Escenarios y reportes (T11)

`CriticalScenarioPlan(sampleCount, scenarios)` es inmutable, ordenado y ligado a la cantidad de muestras de la solicitud. Las fábricas `voltageDrop`, `overload` y `overvoltage` exigen que el valor de la muestra esté respectivamente por debajo o por encima del umbral proporcionado; `tamper` conserva las mediciones del perfil. Los códigos son cadenas no vacías elegidas por el caller. `ScenarioTelemetryGenerator.generateSmartMeter(...)` y `generateMacroMeter(...)` decoran los iteradores T10 sin cambiar su contrato base ni su estado por dispositivo.

`CriticalTelemetryScenario.lastGasp(...)` requiere un ordinal de recuperación, un código de recuperación y potencia explícita de interrupción. Emite el registro Last Gasp, suprime las muestras intermedias y reanuda en el ordinal configurado; la integración energética usa la potencia configurada también desde la muestra Last Gasp. Ningún evento implica por sí mismo voltaje nominal, severidad o catálogo oficial.

`FieldReportGenerator.generate(topology, terminalId, schedule)` valida el terminal contra `TopologySnapshot`, devuelve un iterador de `FieldReport` y mantiene el orden dado por el caller. Se modelan los cuatro ejemplos respaldados en F7 y el tipo de activo provisional de la propuesta R1. Los IDs de fusible y acometida no pueden validarse contra inventario porque esos tipos no existen en T09; los activos transformador sí se verifican. `FieldReport` no contiene campos de R12. La API es un modelo de simulación local: T02 sigue pendiente, por lo que no supone esquema de wire, autorización, categoría, prioridad ni receptor.

## Ejecución acotada (T12)

`SimulationRunner.run(deviceStreams, options, handler)` recibe un `Iterator<DeviceStream>` que puede crear cada stream cuando el runner solicita su siguiente elemento. Cada stream contiene identidad, tipo (`SMART_METER`, `MACRO_METER` o `FIELD_TERMINAL`) e iterador perezoso de `TelemetryReading` o `FieldReport`. Un único worker consume cada stream, por lo que el orden y el estado de la secuencia individual se conservan; el orden global de intercalado no es determinista.

`RunOptions` fija `maxConcurrentDevices`, `maxPendingDeviceStreams`, el intervalo mínimo entre ofertas reales y el timeout para cerrar workers. El pool tiene tamaño fijo; la cola de tareas y la cola de completados tienen límites ligados a esas opciones. Al llegar al límite, el runner deja de pedir streams y aplica contrapresión al iterador de origen; no descarta streams por saturación. `RunSummary` informa streams enviados/completados/fallidos, mensajes generados/ofrecidos/completados/fallidos, mensajes generados que no llegaron al callback, waits por contrapresión y picos activos/pendientes.

Los `timestamp` y `cumulativeKwh` se calculan antes desde T10/T11 con el tiempo simulado de `GenerationRequest.cadence()` y su `sampleCount`; el intervalo de pared de `RunOptions` solo regula la velocidad de las llamadas al callback. Ponerlo en cero acelera la oferta sin cambiar fechas, muestras ni integración energética. No fija duración independiente: el caller expresa la duración simulada con la cantidad y cadencia de sus iteradores (duración entre primera y última muestra: `(sampleCount - 1) × cadence`).

La llamada es síncrona. Interrumpir al hilo que ejecuta `run` cancela futures y workers, espera su cierre y propaga `InterruptedException` preservando la interrupción. Si el callback bloqueante no coopera con la interrupción, el runner informa un error suprimido de cierre; Java no permite finalizar con seguridad ese código caller-owned. En T13 `TransportEmissionHandler` conecta un `TransportAdapter`; el retorno exitoso exige respuesta positiva correlacionada del adaptador, y los errores detienen el stream sin retry. Ningún resultado demuestra persistencia o entrega confiable.

## Puerto de transporte y estado provisional (T13)

`TransportAdapter.send(TransportEnvelope)` es el puerto Java usado por un `TransportEmissionHandler` como callback de `SimulationRunner`. La envoltura conserva el payload inmutable, `runId`, tipo/dispositivo, `messageId` determinista y secuencia local positiva (ordinal T12 + 1). `TransportResult` distingue ACK correlacionado, rechazo explícito, respuesta no clasificable, timeout, conexión fallida, error de protocolo y otro error. Timeout y conexión no se convierten en rechazo ni confirmación. El ACK no significa persistencia; el nivel devuelto por un receptor se conserva como texto opaco.

`IceClientConfiguration` requiere referencias de proxy para telemetría y reportes, timeout de invocación en milisegundos completos y zona horaria explícita para reportes cuyo modelo usa `Instant`. Quien crea el handler le transfiere propiedad del adaptador y debe usar try-with-resources. `BoundedAttemptRegistry(capacity)` conserva solo los últimos intentos y cuenta los desalojados; no persiste datos.

No se encontró un Slice compartido aprobado por P1/P3/P4. `P2-CONTRACT-01 v0.1` está en `src/main/slice/proposal` y el cliente se incluye en el artefacto bajo ese contrato provisional. La conversión de `BigDecimal` a Slice `double`, la proyección de `Instant` a la cadena del reporte y el catálogo de eventos deben revisarse al recibir el contrato definitivo. No se habilita retry automático ni se considera la prueba loopback como aceptación de AT-04 con receptores reales.

## Ejemplo de topología

```java
import edu.icesi.smartgrid.ami.simulador.domain.Circuit;
import edu.icesi.smartgrid.ami.simulador.domain.EntityId;
import edu.icesi.smartgrid.ami.simulador.domain.FieldTerminal;
import edu.icesi.smartgrid.ami.simulador.domain.MacroMeter;
import edu.icesi.smartgrid.ami.simulador.domain.SmartMeter;
import edu.icesi.smartgrid.ami.simulador.domain.Transformer;
import edu.icesi.smartgrid.ami.simulador.topology.TopologySnapshot;
import java.util.List;

var topology = new TopologySnapshot(
    List.of(new Circuit(new EntityId("C-1"))),
    List.of(new Transformer(new EntityId("T-1"), new EntityId("C-1"))),
    List.of(new SmartMeter(new EntityId("SM-1"), new EntityId("T-1"))),
    List.of(new MacroMeter(new EntityId("MM-1"), new EntityId("T-1"))),
    List.of(new FieldTerminal(new EntityId("FT-1"))));

topology.validateSmartMeterAssociation(new EntityId("SM-1"), new EntityId("T-1"));
```

La construcción rechaza IDs repetidos dentro de un tipo y asociaciones huérfanas. Las relaciones y terminales se conservan como inventario tipado; los terminales no se enlazan a la jerarquía eléctrica porque el contrato de reporte aún no define esa asociación. Los accesos `require*` fallan explícitamente y las vistas están ordenadas e inmutables.

El generador requiere obtener el dispositivo desde `TopologySnapshot` y que el caller proporcione un perfil determinista usando `SampleContext.sampleSeed()`. El iterador conserva estado solo para esa secuencia; reiniciarlo con la misma solicitud y perfil puro reproduce la misma salida. Los códigos de evento no se validan contra un catálogo provisional.

## Build y pruebas

Requisitos fijados por T00: JDK 21, Maven 3.9.16, Ice 3.7.11 y `slice2java` 3.7.11. Ice es dependencia productiva porque el adaptador cliente vive en `src/main`. El Slice de smoke se genera solo para pruebas; P2-CONTRACT-01 se genera desde el source set principal.

Desde la raíz del repositorio:

```powershell
mvn -f src/simulador-ami/pom.xml clean verify
mvn -f src/simulador-ami/pom.xml dependency:tree
```

`verify` ejecuta pruebas unitarias (Surefire) y de integración loopback (Failsafe). Estas últimas ejercitan por TCP los bindings generados del Slice provisional no aprobado, con communicators cliente/servidor separados; no prueban integración con receptores P3/P4 ni implican aceptación de transporte.

## Corridas configurables (T14)

`SimulationRunConfiguration.fromProperties(Properties)` valida una configuración externa estricta. `SimulationMain` carga un archivo `.properties`, crea topología y flujos deterministas y resuelve `transport.adapter_id` como `local` o `ice`; en modo Ice lee endpoints proxy desde la configuración, sin valores productivos codificados. `SimulationRunExecutor.run(...)` comprueba que los conteos coincidan con `TopologySnapshot`, crea un stream perezoso por dispositivo y delega al `SimulationRunner`. La factory reutiliza T10/T11 (perfiles de medición, escenarios críticos y agendas de reportes) sin fijar curvas o umbrales oficiales.

Perfiles aceptados:

- `REPLAY`: repetir semilla/configuración y factory determinista. Use `SimulationRunConfiguration.newRunId()` para cada ejecución; esto conserva payloads lógicos, pero cambia los IDs correlacionados de cada run.
- `BURST`: exige `execution.minimum_wall_interval_ms=0`. Solo elimina pacing de pared; no altera timestamps simulados, cantidad de muestras ni acumulación de energía.
- `FAILURE_INJECTION`: exige selectores explícitos por tipo de fuente, ID de dispositivo y secuencia 1-based, con un resultado configurado distinto de ACK. Esos mensajes reciben un resultado sintético sin llamar al adapter delegado; el resto sí se envía. No hay retry.

La configuración documentada usa estas claves: `run.id`, `profile`, `seed`, `simulated.start` (ISO-8601 Instant), `zone`, `cadence.seconds`, `cadence.deviation_reason`, `sample.count`, `consumer.profile`, `devices.smart_meters`, `devices.macro_meters`, `devices.field_terminals`, `execution.max_concurrent`, `execution.max_pending`, `execution.minimum_wall_interval_ms`, `execution.termination_timeout_ms`, `transport.adapter_id`, `attempt.buffer_capacity` y `scenario.id`. Cadencias distintas de 30/60 segundos requieren declarar `cadence.deviation_reason`. Para `FAILURE_INJECTION`, `failure.count=N` habilita `failure.0.source_kind`, `failure.0.device_id`, `failure.0.sequence`, `failure.0.outcome` y así sucesivamente. Las propiedades desconocidas se rechazan.

La duración simulada es `(sample.count - 1) × cadence.seconds`; `RunManifest.wallDuration` mide por reloj monotónico el tiempo real de ejecución y no se compara ni sustituye por esa duración lógica. El manifiesto solo se devuelve al finalizar normalmente el runner; una cancelación propaga `InterruptedException`, cierra el adapter y no produce un manifiesto parcial. Es una limitación actual: no se infieren mensajes cancelados a partir de una secuencia no materializada.

`RunManifest` permanece en memoria y `SimulationMain` informa sus métricas resumidas por stdout. Incluye configuración, resumen del runner, duración real/simulada, estado final, intentos por categoría y por dispositivo, registros recientes retenidos y evicciones. Expone throughput local, media de llamada y proporción de ACK cuando sus denominadores son evaluables; no son métricas end-to-end. `BoundedAttemptRegistry` limita el ring de muestras y mantiene contadores agregados O(dispositivos), sin guardar cada mensaje. `ACKNOWLEDGED` confirma únicamente la etapa opaca informada por el adapter; no demuestra recepción persistente. Timeout es ambiguo. P2-CONTRACT-01 v0.1 y el cliente Ice permanecen provisionales hasta aprobación compartida.

Ejemplo mínimo de resolución desde el caller:

```java
Properties external = new Properties();
try (var reader = java.nio.file.Files.newBufferedReader(configPath)) {
    external.load(reader);
}
var config = SimulationRunConfiguration.fromProperties(external);
RunManifest manifest = SimulationRunExecutor.run(
    config, topology, streamFactory, adapterId -> adapterCatalog.create(adapterId));
```

`scenario.id` y los perfiles/funciones suministrados a `DeviceStreamFactory` son referencias caller-owned, no se inspeccionan ni serializan. Para replay reproducible el caller debe mantener inmutables y versionados esos parámetros y la implementación de sus funciones. La cancelación no produce métricas parciales y `newRunId()` no es un registro global de unicidad.


## Ejecución y transporte implementados (actualización 2026-11-29)

Este bloque corrige las notas anteriores de T13/T14: el módulo ahora incluye `SimulationMain`, un ejecutable basado en `Properties`, y `ProvisionalIceTransportAdapter`. El Slice P2-CONTRACT-01 v0.1 se genera desde `src/main/slice/proposal/` y se incluye en el JAR con etiqueta provisional explícita. No es un contrato acordado por el equipo. Ice 3.7.11 es dependencia productiva porque este adaptador ya está en `src/main`.

Desde la raíz, se ejecuta la configuración sintética versionada:

```powershell
mvn -f src/simulador-ami/pom.xml org.codehaus.mojo:exec-maven-plugin:3.5.0:java '-Dexec.mainClass=edu.icesi.smartgrid.ami.simulador.execution.SimulationMain' '-Dexec.args=src/simulador-ami/simulation.properties.example'
```

```shell
mvn -f src/simulador-ami/pom.xml org.codehaus.mojo:exec-maven-plugin:3.5.0:java -Dexec.mainClass=edu.icesi.smartgrid.ami.simulador.execution.SimulationMain -Dexec.args=src/simulador-ami/simulation.properties.example
```

La configuración de ejemplo define IDs y mediciones sintéticas explícitas; no representa activos ni valores inspeccionados del dataset docente. `topology.<tipo>.count` y las claves numeradas definen circuitos, transformadores, Smart Meters, macromedidores y terminales con validación de referencias. `scenario.event.N.*` configura eventos críticos por dispositivo/ordinal y `field_report.N.*` configura reportes independientes. `measurement.*` exige voltaje y potencias base en kW. No hay valores ni endpoints productivos por defecto.

`transport.adapter_id=local` usa `LocalValidationTransportAdapter`: su resultado `LOCAL_VALIDATED` significa validación y aceptación en memoria local, no envío de red ni persistencia. `transport.adapter_id=ice` requiere `ice.telemetry_proxy`, `ice.field_report_proxy`, `ice.invocation_timeout_ms` e `ice.field_report_zone`; Ice llama a ambos proxies por TCP con el timeout configurado. Esos endpoints se suministran en configuración externa y no se guardan en el ejemplo. No se reintenta automáticamente. Timeouts quedan ambiguos; estados y correlación se conservan en las métricas del manifiesto emitidas por stdout.

La conversión a Slice mantiene los siete campos R12 (`meterId`, `transformerId`, `timestamp`, `voltageRms`, `activePower`, `cumulativeKwh`, `eventCode`) y separa metadatos de corrida/secuencia. El mapping provisional convierte el valor Java de potencia activa en kW a `activePower` sin escala: la unidad wire requiere confirmación del equipo. Se rechazan conversiones double no finitas y subdesbordamientos no nulos. Los reportes conservan zona explícita al proyectar `Instant` a la cadena Slice propuesta. La respuesta positiva se cuenta como ACK de la etapa opaca reportada; no se trata como prueba de persistencia.

`IceContractIT` ejercita cliente y servant mediante TCP loopback real (comunicadores separados, collocation apagado), incluso fallos, timeout y recibos. No sustituye pruebas contra los receptores externos de P3/P4. `SIM-T14-01` sigue siendo una limitación: el manifiesto local no reconstruye las factories y planes que aporta el caller.
