# Herramientas de P4 para el experimento

Node.js 20 o superior, sin instalar dependencias npm. Este harness ya puede prepararse sin que existan los endpoints de los compañeros. La ejecución comparativa sigue requiriendo los gates del README: no fabrica un emisor ni un baseline.

## Controlador de corrida

Copiar `run.example.json` a configuración local y completar los campos pendientes, comandos, agenda, digest y recursos reales. Las rutas se resuelven respecto al archivo de configuración. Cada comando es un array de argumentos, sin shell; usar el ejecutable real (`node`, `java`, etc.), no funciones de PowerShell ni cadenas con `&&`. No poner contraseñas en argumentos/configuración; se hereda el entorno del proceso.

```powershell
node tests/performance/run.mjs preflight tests/performance/run.local.json distributed
node tests/performance/run.mjs run tests/performance/run.local.json distributed tests/performance/results/distributed-01
node tests/performance/run.mjs run tests/performance/run.local.json monolith tests/performance/results/monolith-01
```

`preflight` valida archivos, digest, límites y comandos sin iniciar carga. `run` ejecuta un destino: primero el emisor en primer plano, después el recolector hasta su corte de drenaje. Usa un `runId` físico nuevo, conserva la misma agenda/digest lógico, mide con reloj monotónico del controlador y rechaza directorios de salida existentes. La agenda se verifica antes y después. Conservar el mismo archivo de configuración para A/B y cambiar solo destino/directorio. Los comandos reciben sustituciones literales `{runId}`, `{outputDir}`, `{scheduleFile}`; el resto se pasa como argv, sin interpretación de shell.

El emisor y recolector deben finalizar en primer plano: el controlador tiene timeout y detiene su proceso directo; si un adaptador crea descendientes/servicios, debe gestionar su cierre. El timeout invalida la corrida y conserva logs; no iniciar la siguiente hasta verificar su cierre. Un comando fallido, evidencia inválida o digest distinto deja `manifest.json` en `FAILED`, nunca en completado. Los logs stdout/stderr y el manifiesto quedan junto a la evidencia. Las salidas no se versionan por defecto.

## Contrato que P2/P3 deben adaptar (propuesta de harness P4)

El emisor debe usar los IDs y contenido lógico de la agenda P2, y escribir en `{outputDir}`:

- `sender-manifest.json`: objeto con `runId`, `scheduleSha256`, `plannedMessages`, iguales a la corrida solicitada. La agenda lógica es común; la correlación física se adapta al `runId` de cada corrida.
- `offered.jsonl`: un objeto por intento **efectivamente ofrecido**, con `messageId` y `attempt` entero positivo. Reintentar conserva ID; no repetir el mismo par en el log. Los planificados que no llegaron al transporte no se incluyen y aparecen como `notOffered`.
- `sender-rejections.json` opcional: array de IDs rechazados definitivamente por validación/contrato. No incluir timeouts, errores ambiguos ni un simple ACK de cola. El recolector consulta igualmente el backend para no ocultar un procesamiento observado.

El recolector escribe `outcomes.jsonl`: objetos con `messageId` y `status` (`COMPLETED`, `REJECTED`, `DEAD`, `UNKNOWN`). Debe registrar evidencia del procesamiento final, no del ACK de ingesta. Es válido observar varias etapas del mismo ID: éxito definitivo prevalece sobre rechazo anterior, sin contar varios procesamientos. IDs ajenos y estados desconocidos invalidan el resumen. `DEAD` forma parte del conjunto de rechazo/fallo definitivo R, y se informa adicionalmente como subconjunto `deadSubset`.

Puede incluir `latencyMs` únicamente con `clockBasis=same-client-monotonic`: primer intento y confirmación final medidos por el mismo cliente/reloj. El recolector HTTP incluido **no calcula esa latencia**: conserva timestamps DB como diagnóstico; el resumen devuelve percentiles null cuando no hay muestras válidas. No comparar esa ausencia de medición con una latencia del monolito como si fuera cero.

El recolector distribuido ya está implementado en `collect-distributed.mjs`: consulta hasta 16 IDs en paralelo, valida `messageId/runId`, espera `COMPLETED/DEAD` y deja el resto `UNKNOWN` al corte. Las consultas también consumen recursos del experimento: registrar su efecto, usar la misma estrategia de observación para ambos destinos o declarar la diferencia. P3 entrega un recolector equivalente para su API; mientras falte, `preflight` debe rechazar esa configuración.

## Métricas implementadas y límites

El resumen concilia N=P+R+M, intentos/reintentos y no ofrecidos. Tasas con N=0 son null; no acredita éxito sin oferta. Throughput usa la duración total desde inicio del controlador hasta fin del recolector, **incluido drenaje**, y se etiqueta así. No se inventa throughput de ventana de oferta ni latencia extrema a partir de datos que no existen. Percentiles por nearest-rank, con tamaño de muestra explícito.

Memoria O(IDs + intentos): `maxIds` predeterminado 1000000 y hasta 100 intentos por ID. Se rechaza evidencia mayor sin truncarla; ajustar límites solo según recursos medidos. La escala de millones del enunciado no está demostrada por estas herramientas. El harness conserva campos de hardware/contexto suministrados por el equipo.

Para recursos de un despliegue Docker, iniciar en otra terminal `node tests/performance/sample-docker.mjs SALIDA_NUEVA.jsonl SEGUNDOS INTERVALO_MS ID_CONTENEDOR...`. Seleccionar explícitamente todos los contenedores del experimento (DB, broker, API, workers o baseline); no inspecciona otros contenedores por defecto. Guarda snapshots crudos Docker de CPU/memoria/I/O/red, intervalo real de captura y duración/interrupción; no descarta unidades ni las convierte arbitrariamente. Registrar la ruta en el manifiesto. Usar mismo muestreo/presupuesto para ambos destinos. Cada captura tiene incertidumbre `collectionMs`; no afirmar simultaneidad exacta ni sumar máximos independientes. Docker inaccesible o contenedor faltante deja error visible y salida no exitosa. No se ejecutó este sampler contra un experimento real; captura del monolito fuera de Docker requiere instrumento equivalente acordado con P3.

## Exportación y equivalencia R7

```powershell
node tests/performance/export-distributed-r7.mjs http://127.0.0.1:8080 RUN_ID tests/performance/results/distributed-r7.jsonl
node tests/performance/compare-r7.mjs MONOLITO.jsonl DISTRIBUIDO.jsonl
```

Exportación exclusivamente de un run completo, con doce meses por circuito, IDs únicos, zona/versiones/JAR coincidentes. El archivo de salida debe ser nuevo; un fallo elimina únicamente el archivo incompleto creado por ese comando. Lee resultados por partición y genera filas normalizadas; el comparador no depende del orden de las filas ni del orden de flags. No exporta cálculos anuales ficticios si falta el proveedor histórico.

Contrato plano: `entity_type` (TRANSFORMER/CIRCUIT), `entity_id`, `month` (YYYY-MM), `macro_kwh`, `smart_kwh`, `loss_kwh`, `loss_pct`, `coverage_fraction`, `expected_count`, `observed_count`, `quality_status`, `quality_flags`, `classification`, `data_version`, `topology_version`, `normalization_version`, `policy_version`, `reporting_zone`, `analytics_jar_sha256`. P3 debe exportar la misma representación desde su cálculo secuencial.

Valores decimales como **texto decimal sin exponente** o null; el backend P4 serializa `BigDecimal.toPlainString()` para conservar precisión. `0` y null son distintos; `1.00` y `1` son el mismo decimal. Se comparan energías, población, calidad, clasificación, zona, versiones y huella real del JAR, sin convertir decimales a Number. Detecta claves faltantes/duplicadas y metadatos mezclados; dos archivos vacíos no acreditan equivalencia. Solo después de equivalencia y presupuesto/ventanas compatibles se puede analizar speedup; el comparador no lo calcula a partir de archivos incorrectos.

## Validación local realizada

`node --test tests/performance/tests/offline.test.mjs`: nueve casos con archivos temporales y adaptadores sintéticos exclusivamente locales, sin enviar carga a un backend. Cubre conciliación, ACK incorrecto, relojes incompatibles, ausencia de oferta, decimales grandes, null/zero, duplicados/faltantes, preflight, controlador con rutas con espacios, no sobrescritura, digest alterado y replay tras fallo del consumidor SSE. No acredita integración Ice, recuperación de workers, dataset real ni rendimiento comparativo.
