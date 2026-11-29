# T15–T19 — preparación de dataset anual y handoff P3/P4

**Fecha:** 2026-11-29

**Responsable:** Persona 2.
**Alcance:** lectura, inspección, validación, normalización y entrega de lotes/componentes reutilizables. La persistencia definitiva, configuración de bases de datos y verificación de consulta pertenecen a P3/P4.

## Estado del bloque

| Tarea | Estado P2 | Evidencia / pendiente |
|---|---|---|
| T15 — inventario y perfilado real, AT-08 | **Parcial; sin evidencia de contenido** | SSH llegó al host, pero no pasó la verificación de host. No se obtuvieron tamaños ni muestras. Se dejó un inspector read-only que consulta los seis archivos con ventanas pequeñas. |
| T16 — mapeo, topología, validación/cuarentena, AT-09–11 | **Parcial** | API genérica de mapeo validado y diagnóstico. No se seleccionaron columnas ni estrategia sin esquema real. Se reutiliza `TopologySnapshot` de R7 para validar IDs, relaciones y asociaciones. |
| T17 — streaming y lotes, AT-10–11 | **Parcial** | Lector CSV de una pasada, hash y lotes de salida acotados con sink intercambiable. No existe mapeo docente, checkpoint de carga ni sink de persistencia P2. |
| T18 — reejecución, recuperación, conciliación, AT-10–11 | **Parcial** | Tests verifican digest y reconciliación de filas. Idempotencia, reinicio y tolerancia de balances anuales requieren fuente, mapeo y protocolo de sink aprobados. |
| T19 — entrega del histórico real y manifiesto, AT-08–10 | **Pendiente sobre año real** | No hubo acceso a filas. P2 preparará la versión/digest/lotes y entregará errores y cobertura; P3/P4 hacen la persistencia definitiva y consultan su arquitectura. |

No se ejecutó análisis anual ni carga. No se implementaron/configuraron tablas, SQL, repositorios, JDBC, migraciones o infraestructura. No se descargaron datos ni se instalaron herramientas en el servidor.

## Inspección docente: evidencia observada y bloqueo

Los seis nombres de archivo y la ruta son los suministrados por el usuario:

- `balance_mensual_referencia.csv`
- `circuitos.csv`
- `eventos_cuadrillas.csv`
- `medidores.csv`
- `telemetria_ami_piloto.csv`
- `transformadores.csv`

No se verificaron existencia, tamaño por archivo, volumen total de 50 GB, codificación, BOM, separador, encabezados, tipos, nulos, cardinalidad, orden de filas, referencias, relaciones, cobertura, cadencia, fechas, zona, unidades, signo, resets o semántica del balance de referencia. No hay muestra ni diccionario. No se inventan encabezados ni se afirma compatibilidad real.

**Bloqueo exacto:** `ssh -o BatchMode=yes -o ConnectTimeout=8 swarch@10.147.20.65 ...` terminó `Host key verification failed`. Con diagnóstico `-vvv`, TCP/22 conectó y el servidor anunció `OpenSSH_9.6p1 Ubuntu-3ubuntu13.20`; el endpoint presentó la clave Ed25519 `SHA256:xP1Z4YgaS2uidLi4hSex/AKtQAo2XlMAwJSu93jPy30`. La clave no estaba confiada en `known_hosts`, por lo que el cliente abortó antes de autenticarse. No se aceptó automáticamente, no se desactivó `StrictHostKeyChecking`, no se pidió contraseña ni se modificó configuración local/remota.

Tras confirmar la huella con una fuente independiente del responsable del servidor, revisar la entrada local con `ssh-keygen -F 10.147.20.65` y configurar la confianza/identidad SSH existente, repetir:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/datos/inspeccionar-remoto.ps1
```

El script solo usa OpenSSH en `BatchMode` y `StrictHostKeyChecking=yes`. En el host ejecuta Python 3 de biblioteca estándar y lee `stat` más hasta 4 KiB en cada ventana de inicio, mitad y final de cada archivo. No recorre el archivo completo, no instala ni escribe en el servidor y no descarga los CSV. Reporta muestras pequeñas, candidato de encoding/delimitador y encabezados. La prueba local estática del script no se conecta por SSH. Si después de validar la clave falla la autenticación, se debe registrar ese error exacto y corregir únicamente la identidad/autorización existente.

## Esquemas, tipos y semántica

Los esquemas reales siguen pendientes. Por consiguiente, ninguna de estas decisiones se fijó por inferencia:

- **Topología:** claves, campos de relación y vigencias no observados. El dominio existente es circuito → transformador → macromedidor/Smart Meter por asociación temporal, pero la figura F9 es ilustrativa; no confirma el layout de `medidores.csv` ni la existencia de macromedidores de circuito.
- **Tiempo:** timestamp, formato, offset/zona, cadencia, huecos, ambigüedad DST y frontera de mes pendientes. Se requiere parser estricto y política explícita al convertir hora local a `Instant`.
- **Energía:** no se conoce si la fuente entrega contador acumulado, energía por intervalo, potencia media/instantánea o agregado mensual. Tampoco se conocen unidad, escala, signo, rollover/reset o integración. El mapeo debe elegir explícitamente `NormalizationStrategy`, `EnergySourceUnit` y políticas R7 existentes; magnitudes no se usan para inferir unidad.
- **Identidad/procedencia:** no se conoce si existe ID estable de registro. La API conserva ruta, fila, línea, configuración de decoding y digest SHA-256 de bytes. El mapeo de `sourceRecordId` debe basarse en un ID real o en una regla versionada y repetible acordada, nunca en un identificador inventado silenciosamente.
- **Eventos:** `eventos_cuadrillas.csv` requiere mapping y validación propios. Sus reportes se conservan separados de observaciones eléctricas y balances.
- **Balance de referencia:** no se verificaron su granularidad, alcance de entidad, cobertura, unidad, zona, redondeo o inclusividad. Solo será oráculo cuando coincidan entidad/periodo/topología/unidad/semántica con la salida R7. La tolerancia debe derivarse de precisión/redondeo documentados; si las magnitudes son exactas, se compara decimal exacto. No hubo comparación ni ajuste artificial de R7.

El archivo [`scripts/datos/mappings/dataset.properties.example`](../../../scripts/datos/mappings/dataset.properties.example) enumera parámetros vacíos de ruta, mapping y semántica. No contiene nombres de columnas docentes. Completar una copia fuera del repositorio tras inspección y revisión del diccionario.

## Implementación local

### Archivos creados

- `src/analitica-comun/src/main/java/edu/icesi/smartgrid/ami/analitica/dataset/CsvStreamingReader.java`
- `src/analitica-comun/src/main/java/edu/icesi/smartgrid/ami/analitica/dataset/CsvRow.java`
- `src/analitica-comun/src/main/java/edu/icesi/smartgrid/ami/analitica/dataset/CsvDiagnostic.java`
- `src/analitica-comun/src/main/java/edu/icesi/smartgrid/ami/analitica/dataset/CsvReadSummary.java`
- `src/analitica-comun/src/main/java/edu/icesi/smartgrid/ami/analitica/dataset/CsvColumnMapping.java`
- `src/analitica-comun/src/main/java/edu/icesi/smartgrid/ami/analitica/dataset/CsvRowMapper.java`
- `src/analitica-comun/src/main/java/edu/icesi/smartgrid/ami/analitica/dataset/RecordMappingException.java`
- `src/analitica-comun/src/main/java/edu/icesi/smartgrid/ami/analitica/dataset/DatasetCsvProcessor.java`
- `src/analitica-comun/src/main/java/edu/icesi/smartgrid/ami/analitica/dataset/DatasetProcessingSummary.java`
- `src/analitica-comun/src/main/java/edu/icesi/smartgrid/ami/analitica/dataset/SourceProvenance.java`
- Pruebas: `src/analitica-comun/src/test/java/edu/icesi/smartgrid/ami/analitica/dataset/CsvStreamingReaderTest.java`.
- Herramientas/configuración: `scripts/datos/inspeccionar-remoto.ps1`, `scripts/datos/tests/inspector-script-test.ps1`, `scripts/datos/mappings/dataset.properties.example` y `scripts/datos/README.md`.

### API de preparación

`CsvStreamingReader.read(Path, Charset, char, int, CsvHeaderConsumer, CsvBatchConsumer, CsvDiagnosticConsumer)` permite validar mapping contra la cabecera antes de empezar a procesar filas. Para mapear registros se ofrece:

```java
DatasetProcessingSummary process(
    Path source,
    Charset charset,
    char delimiter,
    int batchSize,
    CsvColumnMapping mapping,
    Set<String> requiredRoles,
    CsvRowMapper<T> mapper,
    CsvOutputBatchConsumer<T> output,
    CsvDiagnosticConsumer quarantine)
```

El rol semántico apunta a una cabecera observada; el lector no adivina nombres. El mapper transforma y valida valores. Para rechazo individual esperado lanza `RecordMappingException(code, detail)`, que llega a cuarentena con ruta, ordinal de registro, línea física y celdas de esa fila. Una falla de lectura, encoding, sintaxis CSV, esquema/mapping o sink aborta con error; no se reporta un manifiesto completo. `CsvReadSummary` y `DatasetProcessingSummary` reconcilian `input = accepted + rejected` y llevan `SourceProvenance` (ruta absoluta normalizada, charset, separador, SHA-256 de los bytes en la misma pasada). El lector entrega batches inmutables. El diagnóstico expone posición, no promete que callbacks de errores de diferentes lotes lleguen globalmente ordenados.

Los modelos R7 existentes se reutilizan: mappers crean `Circuit`, `Transformer`, `SmartMeter`, `MacroMeter`, `TopologyAssociation` y luego `TopologySnapshot`; este snapshot valida duplicados, huérfanos y asociaciones ambiguas. Para histórico, el mapper crea `EnergyObservation` bajo estrategia/unidad explícitas. El consumidor pasa una partición dispositivo-mes (incluyendo las observaciones frontera que requiere la estrategia) a `R7ProcessingContext.normalize`; agrupa resultados solo del mes para `balanceTransformers` y `balanceCircuits`, y libera filas al cerrarlo. No construir un `R7Request` anual para estos volúmenes.

### Configuración, memoria y ordenamiento

Rutas y dialecto son parámetros del consumidor; no están codificados en el lector. El lector decodifica estrictamente según charset explícito, elimina BOM UTF-8 solo del primer nombre de cabecera y requiere separador explícito. Soporta delimitador y comilla, comillas escapadas y saltos multilínea. Cabeceras vacías/duplicadas detienen el proceso. Filas con distinta cantidad de celdas se rechazan con diagnóstico y se continúa. Errores de sintaxis de comillas no recuperables y filas mayores al límite detienen la lectura. El límite por defecto es 8 Mi caracteres por registro y se puede ajustar al construir `CsvStreamingReader`.

Memoria del lector: **O(batchSize × tamaño del registro + límite del registro)**, independiente del número de filas. La configuración `batch.size` permanece externa; no se fija tamaño de lote antes de medir una muestra. Hash y parseo leen cada archivo una sola vez. Los modelos topológicos R7 sí se conservan como metadatos en memoria, pero no la telemetría anual.

El orden real del dataset no se pudo comprobar. Por tanto, no se afirma que habilite particionado directo. Primero se debe verificar monotonicidad por dispositivo/periodo y orden temporal dentro de dispositivo con una pasada o muestreo representativo. Si no es compatible con flujo por particiones, usar ordenamiento externo configurable: generar runs temporales acotados (por ejemplo, chunks de máximo 256 MiB) ordenados por `(deviceId, timestamp, sourceRecordId)`, hacer merge k-way con fan-in limitado (por ejemplo, 16), retener solo la partición activa, ubicar temporales fuera del repositorio y borrarlos al finalizar o abortar. El límite, espacio libre y política de limpieza deben configurarse/medirse en el host que ejecute el procesamiento. Esta ruta es un diseño contingente, no se ejecutó ni se implementó porque no se sabe si el ordenamiento hace falta.

Eventos de cuadrilla y su salida se procesan por un mapping/sink separado. La referencia mensual se mantiene como posible oráculo, no se usa hasta verificar que sus claves/periodo/unidad/scope coinciden. No se implementa almacenamiento definitivo.

## Instrucciones para P3 y P4

1. Obtener acceso de lectura al path externo; guardar rutas y parámetros en configuración local fuera del repositorio. No enviar credenciales en propiedades versionadas.
2. Ejecutar el inspector read-only; completar el mapping solo con cabeceras observadas y diccionario validado. Confirmar con fuente de datos: semántica energética, unidad/signo, zona/offset, resets, relaciones/vigencias y política de duplicados.
3. Compilar/instalar localmente la versión de Persona 2 si los módulos consumidores están en el mismo Maven local:

   ```powershell
   mvn -f src/analitica-comun/pom.xml clean install
   ```

4. Configurar por consumidor `Path`, charset, delimitador, mapping, batch size, `DataVersion`, versiones de topología/normalización, rango y `ZoneId`. Invocar `DatasetCsvProcessor.process`; el sink consume lotes preparados y el sink de cuarentena conserva diagnósticos.
5. Para R7, adoptar una sola política/unidad explícitas y compatibles entre ambos consumidores. Construir/reutilizar `TopologySnapshot`/`TopologyIndex`; normalizar dispositivo-mes con `R7ProcessingContext`; calcular transformadores y circuitos por mes; clasificar en orden mensual con `R7ClassificationCursor`. Llevar resultados, digest, cobertura, rechazos y versiones como manifest lógico.
6. Mantener `eventos_cuadrillas.csv` separado de telemetría. Usar `balance_mensual_referencia.csv` solo después de probar compatibilidad de claves, granularidad, meses cubiertos, unidades, topología y redondeo. Reportar cada diferencia con valores y tolerancia documentados; no cambiar R7 para perseguir coincidencias.
7. Cada arquitectura integra los lotes con su propia persistencia y verifica consulta, conteos y versión lógica. Persona 2 no crea ni configura esos destinos. Para reanudar, los propietarios del sink deben asegurar idempotencia por identidad de fuente/mapping/política y confirmar el lote antes de checkpoint.

El snippet de integración está también en [README de analitica-comun](../../../src/analitica-comun/README.md) y la guía de preparación breve en [scripts/datos](../../../scripts/datos/README.md).

## Pruebas y comandos

| Comando | Resultado observado |
|---|---|
| `mvn -f src/simulador-ami/pom.xml clean verify` | `BUILD SUCCESS`; Surefire 68 + Failsafe 15 = 83; 0 fallos, 0 errores, 0 omitidas. |
| `mvn -o -f src/simulador-ami/pom.xml org.apache.maven.plugins:maven-dependency-plugin:3.7.0:tree -Dscope=test` | `BUILD SUCCESS`; Ice 3.7.11 aparece solo en test. |
| `mvn -o -f src/simulador-ami/pom.xml org.apache.maven.plugins:maven-dependency-plugin:3.7.0:tree -Dscope=runtime` | `BUILD SUCCESS`; sin dependencias runtime. |
| `mvn -f src/analitica-comun/pom.xml clean verify` | `BUILD SUCCESS`; 125 pruebas, 0 fallos/errores/omitidas. |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/datos/tests/inspector-script-test.ps1` | PASS: sintaxis PowerShell y guardas read-only; no hizo conexión. |

Las pruebas CSV usan entradas temporales pequeñas, no copian ni pretenden representar el esquema docente. `CsvStreamingReaderTest` (7) verifica delimitador/comillas/multilínea/BOM, UTF-8 y error de encoding, filas inválidas, cabeceras repetidas, conversión decimal explícita, mapeo, cuarentena, lotes, hash y reconciliación. `DatasetR7CompatibilityTest` (1) transforma un CSV sintético en observaciones R7 con procedencia y verifica el balance por transformador. La suite R7 existente mantiene sus tests de duplicados/topología, normalización/unidades/solapamientos y procesamiento por particiones. No hubo muestra real, frontera temporal docente, referencia compatible, repetición/reanudación contra sink ni ejecución de los 50 GB.

## Toolchain, límites y dependencias abiertas

- **Java:** JDK 21, requerido por `maven.compiler.release=21` y `List.getFirst()`/`getLast()` de la implementación.
- **Maven:** usa el wrapper ambiental `mvn` y las dependencias actuales de `analitica-comun`; no se añadieron dependencias productivas.
- **Inspección SSH:** OpenSSH local y Python 3 estándar preinstalado en el servidor. No se instaló software remoto. La presencia de Python 3 aún debe verificarse cuando pase el host-key handshake.
- **Pendientes externos:** clave del servidor confirmada por canal confiable e identidad autorizada; diccionario/cabeceras reales; semántica histórica; fecha/zona y política DST; tipos de medidor/topología/vigencias; contrato de lote/reinicio del sink de cada P3/P4; decisiones B05 sobre calidad/tolerancias; consulta y versión lógica por P3/P4.
- **Fuera de alcance P2:** DB/JDBC/SQL, esquemas/migraciones, destino definitivo, ejecución de importación anual en producción, pruebas de consulta P3/P4, benchmarks de P4 y T20–T26.

La base local para T20–T26 queda disponible: lector/mapeo configurable, APIs R7 por particiones e instrucciones de consumo. B04 y el contrato del sink que cada consumidor necesite siguen pendientes, sin transferir la persistencia a Persona 2.
