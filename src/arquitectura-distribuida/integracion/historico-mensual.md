# Fuente histórica mensual P4

`MonthlyCsvHistoricalSource` implementa `HistoricalSource` utilizando `DatasetCsvProcessor`, `R7ProcessingContext` y los normalizadores de Persona 2. El build fija su revisión `316db5c7224875f42b53aaebde6a4e2849048825`, donde ya existe el lector CSV. No modifica fuentes ajenas ni consulta PostgreSQL del servidor docente.

## Alcance

Consume un **intercambio mensual preparado**, propuesta local `p4-monthly-v1`. No es el layout del profesor: `energia_acumulada_kwh` del CSV original es un contador; esta fuente no lo suma ni infiere energía mensual. P2 conserva la preparación/normalización del histórico bruto y debe acordar con P3/P4 el formato publicado. Alternativamente puede implementar otra fuente compatible con el SPI existente.

La implementación permite ejecutar la orquestación real con fixtures o con exportaciones mensuales aprobadas; no acredita que se haya procesado el año docente. No se copian los 45 GB al repositorio y no se lee el servidor al ejecutar esta validación.

## Archivos de entrada

`AMI_HISTORICAL_ROOT` apunta a una carpeta de solo lectura con `manifest.json` y un CSV por circuito/mes. El manifiesto declara:

- `format`: `p4-monthly-v1`, `charset`: `UTF-8`, `delimiter`: `,`.
- `strategy`: `MONTHLY_AGGREGATE`, `unit`: `KILOWATT_HOUR`.
- `year`, `dataVersion`, `topologyVersion`, `normalizationVersion`, `policyVersion`, `reportingZone`.
- `topology`: representación JSON de `TopologySnapshot` P2, incluidos circuitos, transformadores, macros, Smart Meters y asociaciones temporales. IDs como objetos `{ "value": "C1" }`; Optional vacío como null; instantes ISO. Debe contener la población esperada aunque no tenga lecturas.
- `policy`: representación de `R7Policy`, con `policyVersion`, `minimumCoverageFraction`, `lossThresholdPct`, `consecutiveMonths`, `percentageScale`, `roundingMode`. Los parámetros son explícitos y no se eligen a partir de los datos.
- `partitions`: objeto con cada ID de circuito y los doce meses. Un descriptor normal contiene `file` (ruta relativa a la raíz) y `sha256` de sus bytes. Un mes sin fuente se declara `{ "missing": true }`; conserva calidad incompleta, no genera energía cero.

Ejemplo de descriptor: `partitions.C1.2026-01 = { "file": "C1-2026-01.csv", "sha256": "<huella SHA-256 real>" }`. El ejemplo es explicativo; todos los circuitos y meses deben declararse. El manifiesto está limitado a 16 MiB para evitar una lectura de configuración sin límite.

Cabecera y filas del CSV de intercambio:

```csv
meter_id,meter_kind,energy_kwh,complete,source_record_id
M1,TRANSFORMER_MACRO_METER,1000,true,M1:2026-01
S1,SMART_METER,800,true,S1:2026-01
```

Esos valores son sintéticos, no mediciones docentes. `energy_kwh` es total mensual decimal, no contador. `complete` exige `true` o `false` literal y evidencia de cobertura de la preparación. `source_record_id` identifica de forma estable el registro preparado. Dispositivo y registro son únicos dentro del archivo. La ausencia de un medidor no se convierte en una fila ficticia.

La lectura usa lotes de 256 filas. Retiene la topología/índice inmutable y las normalizaciones del circuito-mes actual; cada worker procesa los meses consecutivamente. Reutiliza el índice temporal P2 para buscar asociaciones. Rechaza totales mensuales ante una asociación parcial, un traslado de medidor dentro del mes o pertenencia a otro circuito: ese caso necesita preparación con otra granularidad/fuente, no repartir energía por conjetura.

## Integridad y solicitud anual

Calcular SHA-256 de `manifest.json` una vez cerrado el conjunto y enviarlo como `historicalManifestSha256` junto a los campos anuales existentes. Broker y workers deben montar el mismo conjunto. La fuente exige que versiones, año, zona y huella del manifiesto coincidan con la solicitud. Después de leer cada CSV compara el digest calculado por el lector P2 con el descriptor. Un cambio, duplicado o rechazo impide publicar el resultado del job; no se omiten errores para producir un subtotal válido aparente. Rutas absolutas, escapes fuera de la raíz y enlaces a archivos externos se rechazan.

Además se verifica `analyticsJarSha256` contra el JAR P2 realmente cargado. Los balances conservan calidad/cobertura y clasificación del núcleo común; la fórmula no se implementa otra vez en este adaptador.

## Ejecutar y reproducir

```powershell
./infra/scripts/build.ps1 -WithR7
# En infra/.env definir AMI_HISTORICAL_DIR con el directorio preparado y revisado.
docker compose --project-directory infra -f infra/compose.yaml -f infra/compose.r7.yaml up -d --no-build --scale annual-worker=2
```

El override anual selecciona esta clase por defecto y monta el histórico en `/historical` como solo lectura. Ya no exige JAR proveedor externo para usar la clase incluida. Otra implementación puede seleccionarse con `AMI_HISTORICAL_SOURCE`; si reside en un JAR adicional, incorporar también `compose.r7-provider.yaml` y definir `AMI_PROVIDER_JAR`.

Para generar exclusivamente el fixture pequeño y comprobar backend/colas/R7, usar `infra/scripts/validate-local.ps1`. Para probar todo en contenedores, `infra/scripts/validate-deployment.ps1`. Ambos crean sus propios recursos temporales; no son benchmarks. El fixture producido queda en `target/validation-fixture`, ignorado por Git, junto a su solicitud `request.json` y evidencia JSON. Las políticas 15 % / 3 meses de ese fixture son parámetros de prueba.
