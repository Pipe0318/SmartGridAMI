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

Java 21 y Maven bastan para el lector y analítica común; no se añadieron dependencias de runtime. El inspector remoto usa únicamente Python 3 estándar ya instalado. No instala herramientas en el servidor.
