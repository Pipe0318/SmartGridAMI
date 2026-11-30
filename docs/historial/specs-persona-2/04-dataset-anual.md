# Especificación del dataset anual

**OFICIAL:** F1 p. 2 §2.4.4 requiere un año completo de operación del sector piloto. F9 p. 2, nota 1, confirma para verificación/prototipado el listado de circuitos y transformadores en CSV estructurado, así como los registros de datagramas del año seleccionado. El formato CSV está confirmado; nombres/rutas reales, columnas, codificación, delimitador, granularidad, unidades, zona, cadencia del histórico y semántica acumulada/intervalo aún no se conocen. No inventarlos.

## Topología de referencia de la figura 1 (ilustrativa, F9 p. 2)
La jerarquía mostrada es:

```text
Subestación/alimentador principal (34.5 kV / 13.2 kV)
├─ Circuito MT-01 Norte (13.2 kV)
│  ├─ T-101 — M1 — SM-01 residencial, SM-02 residencial
│  └─ T-102 — M2 — SM-03 comercial, SM-04 residencial
└─ Circuito MT-02 Sur (13.2 kV)
   ├─ T-201 — M3 — SM-05 industrial, SM-06 residencial
   └─ T-202 — M4 — SM-07 comercial, SM-08 residencial
```

La figura es ejemplo de relaciones y perfiles, no un listado CSV real ni una exigencia de que el dataset tenga esos IDs, cantidades o proporciones. Muestra macromedidores a nivel de transformador y no representa un macromedidor de cabecera de circuito.

## D0 — Descubrimiento obligatorio (sin modificar fuentes)
Solicitar acceso de lectura y diccionario. Inventariar rutas, tamaños, formatos, compresión, codificación, separadores, cabeceras, tipos, nulos, mínimos/máximos temporales y unidades. Tomar muestras al principio, medio y final de cada tipo de archivo/partición; verificar si hay reinicios, huecos, duplicados y cambios topológicos. Calcular hash de fuentes en streaming cuando sea viable; registrar versión y procedencia. No copiar datos voluminosos a Git.

## Modelo lógico normalizado (propuesta, no columnas docentes)

| Entidad | Campos mínimos lógicos | Integridad |
|---|---|---|
| Circuito | circuit_id | único |
| Transformador | transformer_id, circuit_id | FK válida |
| Dispositivo | device_id, transformer_id, device_type | ID único en namespace acordado; pertenencia válida |
| Lectura | device_id, timestamp, energía o potencia según formato, metadatos de calidad | identidad de lectura según fuente; fecha y unidades válidas |
| Energía mensual | device_id, month, energy_kwh, quality_status, coverage | una fila por dispositivo/mes/política |

Debe identificarse el macromedidor válido para cada transformador y su vigencia. No sumar múltiples macromedidores sin entender su semántica. Terminales no entran en el balance R7 salvo que el contrato confirme una función de medición relevante. Si hay cambios de asociación temporal, utilizar vigencias y atribuir intervalos a la topología aplicable; si no se puede resolver, marcar períodos afectados.

## D1 — Perfilado y conciliación
- Validar llaves, duplicados exactos vs conflictivos, huérfanos, intervalos temporales, meses esperados, cadencia y cobertura por dispositivo. No exigir exactamente 365 días si el año calendario es bisiesto.
- Identificar timestamps ambiguos, unidades mixtas, valores no numéricos/no finitos, energía negativa según semántica y disminuciones de contador.
- No corregir, imputar o descartar silenciosamente. Separar rechazados (motivo, archivo/posición e identidad) y advertencias. Determinar reglas con responsable de datos.
- Para cada partición: filas leídas = filas aceptadas nuevas + duplicados omitidos + rechazadas (categorías excluyentes). Registrar conflictos y su resolución, comparar totales por entidad/mes entre las cargas.

## D2 — Pipeline propuesto
1. Entrada inmutable, lectura streaming por lotes con tamaño configurable.
2. Parser específico del formato real, mapeo explícito de columnas/unidades/tiempo; evitar inferir unidades por magnitud.
3. Validación y normalización; staging y cuarentena, sin publicar una versión parcial como completa.
4. Carga de topología antes de mediciones; insertar por batch, usar claves de identidad, commits acotados y checkpoints verificables si aplica.
5. Verificación de cobertura, conteos y digest lógico; publicación de versión lista para ambos consumidores. Una reejecución con la misma fuente/política no agrega lecturas duplicadas ni altera datos ya aceptados. Diferenciar reanudación de recarga intencional; no truncar sin autorización.
6. Cada arquitectura decide su esquema físico y acceso mediante sus adaptadores; ambas deben obtener idéntico contenido lógico. Si se construyen agregados mensuales, ambos deben tener la misma definición y tratamiento experimental (no precomputar solo para uno).

## Entradas y salidas
Proponer scripts `inspect`, `validate`, `load`, `verify` bajo `scripts/datos/` (nombres y extensión según build/entorno real). Configurar `source_path`, destino, versión, batch size, zona horaria, semántica de lectura, política de duplicados y modo dry-run. Salidas: manifiesto de fuente y carga, mapeo de columnas versionado, cobertura, reporte de rechazados, conteos por mes y entidad, checkpoints y estado final. Dry-run no escribe en base destino.

## Rendimiento y seguridad
Medir tamaño real y RAM disponible; seleccionar lotes después de una prueba pequeña. Evitar lectura total en memoria, bucles de inserts por fila cuando exista bulk load, transferencias repetidas innecesarias y registros completos de cada lectura. Los índices y particiones se acuerdan con responsables de almacenamiento. No registrar credenciales; datos fuera del repositorio, documentar acceso permitido. Si se interrumpe una carga, no publicar el histórico como completo.

## Gate de aceptación
El histórico docente es consultable por ambas implementaciones, con 12 meses esperados identificados, topología reconciliada, unidades y regla de cobertura confirmadas, errores explícitos, versión compartida y una carga reproducible. La presencia de registros rechazados no implica aprobación automática: justificar impacto y decisión. Los fixtures sintéticos no acreditan el cumplimiento de la carga anual real.

## Implementación Java
Preferir herramientas de carga Java coherentes con el repositorio y wrappers de ejecución bajo `scripts/datos/`; usar lectura streaming (por ejemplo, java.nio y un parser CSV compatible con el formato docente), cierre try-with-resources y escritura por lotes. JDBC solo si la persistencia acordada es relacional y el equipo lo autoriza; no imponer un motor ni enviar 50 GB de histórico por Ice. La carga histórica no requiere RPC si el diseño establece acceso directo autorizado al repositorio.

## Propiedad F6
P2 inspecciona, valida, normaliza y prepara el histórico mediante componentes/sinks intercambiables, y entrega datos, manifest, cobertura, rechazos y requisitos a P3/P4. La persistencia definitiva, motores/esquemas físicos, migraciones, índices y consultas de cada arquitectura corresponden a su responsable. P2 no implementa ni configura bases de datos o JDBC; no edita esos módulos ni infraestructura.


## Dependencias de Dorfman F7
La jerarquía circuito → transformador → macromedidor y Smart Meters alimenta `IConsultaTopologia` (C6); históricos alimentan `IConsultaHistorica` (C4). P2 prepara archivos, validación y carga autorizada, no implementa los proveedores productivos de C4/C6. R12 confirma formato temporal de datagrama, no garantiza que el dataset docente use idéntico formato; perfilar antes de convertir y declarar zona, cadencia y semántica.
