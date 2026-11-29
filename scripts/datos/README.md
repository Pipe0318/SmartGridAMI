# Preparación del dataset para P3/P4

Los originales se conservan en su ubicación externa; este directorio no contiene ni debe recibir CSV anuales, credenciales o salidas grandes. Persona 2 expone lectura/mapeo/validación por streaming y resultados preparados. P3/P4 conectan sus lotes al destino que administran.

## Inspección remota de solo lectura

La inspección toma tamaño exacto y ventanas pequeñas (inicio, mitad y final) de los seis CSV; no ejecuta un recorrido de 50 GB, no descarga archivos y no escribe en el servidor. Solo requiere OpenSSH local y Python 3 ya disponible en el servidor:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/datos/inspeccionar-remoto.ps1
```

El script usa `BatchMode=yes` y `StrictHostKeyChecking=yes`. Si termina con `Host key verification failed`, compara la huella con una fuente confiable del propietario del servidor y registra la clave aprobada en el `known_hosts` local. No desactives la comprobación de host. El acceso no pide ni guarda contraseñas.

La sintaxis y las guardas de solo lectura se verifican con:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/datos/tests/inspector-script-test.ps1
```

## Lectura y preparación Java

`CsvStreamingReader` exige charset y delimitador explícitos, respeta BOM UTF-8, comillas y campos multilínea, comprueba cabeceras duplicadas, rechaza filas de ancho incorrecto y emite posiciones físicas/lógicas. Lee en un paso y retiene como máximo el registro actual y el lote configurado. Calcula SHA-256 sobre los bytes de esa misma lectura completa.

`DatasetCsvProcessor` recibe un `CsvColumnMapping` externo (roles semánticos → encabezados observados), un mapper del consumidor, tamaño de lote, sink de lotes y sink de cuarentena. `RecordMappingException` es para errores esperados de conversión/validación por fila; fallos de acceso, charset, sintaxis CSV o configuración abortan explícitamente. El sink no está unido a almacenamiento.

Los nombres de columnas, estrategia de lectura, unidad, zona, formato temporal, cadencia, reglas de reset y política de duplicados deben llenarse después de inspeccionar la fuente y su diccionario. No hay valores docentes asumidos: ver `mappings/dataset.properties.example`.

Para compatibilidad R7, el mapper crea los `EnergyObservation` tipados bajo una `EnergyNormalizationPolicy` explícita. La aplicación conserva una partición acotada dispositivo/mes y usa `R7ProcessingContext.normalize`, seguida por `balanceTransformers(month, partitions)` y `balanceCircuits(month, partitions)`. No use `R7Request` para materializar el año completo. El código de lectura no determina si una columna es contador, energía de intervalo o potencia.

Topología: mapear circuitos, transformadores, medidores y asociaciones a los modelos ya existentes de R7; `TopologySnapshot` valida IDs únicos, relaciones y asociaciones temporales. No se infieren IDs ni se inventa una asociación vigente. Reportes de cuadrilla se leen con mapeo propio y se mantienen fuera del flujo eléctrico.

## Integración de P3/P4

Cada consumidor configura su ruta externa (`Path`/variable de entorno), charset, delimitador, mapeo y tamaño de lote. Implementa un `CsvOutputBatchConsumer<T>` que entregue lotes a su interfaz de preparación/carga; puede consumir el mismo contenido lógico sin que este componente abra conexiones de base de datos. Para R7, reciban `NormalizationResult`/particiones con `DataVersion`, `TopologyVersion`, `NormalizationPolicyVersion`, zona y procedencia compatibles. Conserven hashes, manifest y diagnósticos con la ejecución.

El procesamiento reanudable requiere que el sink del consumidor confirme lotes idempotentemente por digest de fuente, mapeo/política versionados y rango de registros. No hay checkpoint o transacción definitiva en el componente de Persona 2; hasta acordar el contrato del sink, no se publica una carga como completa.

## Espacio temporal si el origen requiere particionamiento externo

El lector y `DatasetCsvProcessor` actuales no crean archivos temporales ni reordenan el origen. Primero debe perfilarse su orden. Si el consumidor necesita particionar/ordenar externamente, debe configurar una ruta scratch dedicada, con permisos del usuario del proceso y espacio libre dimensionado para el input proyectado y las corridas intermedias (puede acercarse o superar el tamaño original). Aísle cada ejecución en un subdirectorio propio identificado por run ID; elimine únicamente ese subdirectorio después de confirmar la salida, nunca el directorio padre compartido. Si se requiere reanudación, conserve y registre los temporales de esa corrida según una política explícita, sin borrar datos de ejecuciones ajenas. Ningún temporal es parte del repositorio ni sustituye el sink persistente P3/P4.

Java 21 y Maven bastan para el lector y analítica común; no se añadieron dependencias de runtime. El inspector remoto usa únicamente Python 3 estándar ya instalado. No instala herramientas en el servidor.


## Estado de acceso de esta continuación

La entrada local de `10.147.20.65` no está presente en `known_hosts`; el intento histórico terminó en `Host key verification failed` antes de autenticar. No se ejecutó el inspector remoto, no se aceptó la huella fuera de banda, no se relajó la verificación y no se descargaron archivos. No existe evidencia observada de tamaños o esquemas. Cuando el propietario confirme la huella por un canal independiente y configure la identidad autorizada, volver a ejecutar el inspector anterior con `StrictHostKeyChecking=yes`.

La API Java existente permite que P3/P4 apliquen `DatasetCsvProcessor` a cualquier `Path` externo, con lectura por streaming, mapping explícito, batches acotados, cuarentena, conteos y SHA-256. El tipo mapper debe codificar las columnas y semánticas verificadas del CSV; el ejemplo de mapping sigue intencionalmente sin nombres de columna ni estrategia docente.

Para contrastar un balance de referencia después de validar su diccionario, mapear ambas fuentes a `ReferenceBalanceComparator.Row` (tipo de entidad, ID, `YearMonth`, unidad y `BigDecimal`) y comparar con tolerancia documentada. Para comparar exportaciones R7 de ambas arquitecturas, usar `R7ResultReconciler` de `analitica-comun`. Ninguna API convierte la inspección de una muestra en validación de año completo.
