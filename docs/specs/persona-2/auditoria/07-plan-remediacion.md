# 07. Plan de remediación

El plan ordena cambios locales de Persona 2 y gates externos. Es una recomendación; este entregable no cambia código, pruebas ni contratos.

## Prioridad 0 — Antes de seguir usando la clasificación

1. Corregir AUD-01: el clasificador debe exigir cobertura conocida y >= al mínimo de la política. Agregar regresiones de transformador y circuito con coverage bajo mínimo, incluyendo que el mes quede NOT_EVALUABLE y reinicie la racha.
2. Corregir AUD-02: cerrar los estados contradictorios de los constructores. Un residual negativo conserva números, flags NEGATIVE_RESIDUAL/REVIEW_REQUIRED y clasificación NOT_EVALUABLE; no debe aceptarse como VALID/NORMAL.
3. Corregir AUD-03: recorrer muestras negativas de forma individual antes de formar pares y emitir rechazo sobre el registro causante. Verificar muestra única y signo negativo en posiciones izquierda/derecha.
4. Resolver AUD-04 en el contrato: preservar NormalizationResult/versiones hasta construir R7Request o incorporar procedencia versionada de fila. Agregar un caso que intente combinar DataVersion distintas y falle.

## Prioridad 1 — Capacidad para el histórico

5. Reemplazar el doble bucle de TopologySnapshot por detección de solapamiento por clave, ordenada temporalmente. Mantener tests de asociaciones iguales, contiguas, superpuestas y de distintos medidores.
6. Introducir índices inmutables de topología reutilizados por petición y normalización; eliminar streams globales repetidos en validaciones por fila. Mantener orden determinista de salida.
7. Revisar el contrato R7Request/R7Result para no exigir retención y copia de todas las filas del año. Definir una partición compatible con rachas por entidad y con las versiones del dataset.
8. Reemplazar la detección de solapamiento densa por un barrido eficiente; conservar el diagnóstico de todos los registros implicados.

## Prioridad 2 — Cerrar la evidencia

9. Actualizar README y descripción del POM para describir T04–T08 existentes, la API y las limitaciones provisionales.
10. Solicitar/publicar el enunciado final, F7 CRC-08, CSV histórico/topológico y diccionario B04. No elegir estrategia productiva hasta conocer unidad, cadencia, zona, límites, semántica de contador/potencia, resets, rollover y reglas de duplicado.
11. Obtener decisión funcional B05 sobre threshold, K, cobertura mínima, residual negativo, población vacía y frontera de circuito/macromedidor. Registrar responsable y versión; no inferir aprobación de una ejecución de fixture.
12. Cuando P3/P4 aporten entornos y autorización, comprobar API, procedencia/versiones y AT-18 en ambos consumidores; mantener cualquier paralelismo fuera del núcleo.
13. Solo con esos insumos, añadir regresión temporal DST explícita y una validación anual que no cargue el conjunto completo en memoria. El benchmark comparativo corresponde a Persona 4 y no forma parte de esta remediación local.

## Criterios de cierre sugeridos

- Las cuatro regresiones AUD-01–04 fallan antes del arreglo y pasan después.
- Ningún estado VALID admite pérdida negativa; ningún balance de cobertura bajo mínimo llega a NORMAL/WATCH/CRITICAL.
- Una medición POWER_SAMPLES negativa queda atribuida y rechazada aun cuando esté aislada.
- Mezclar particiones con diferentes versiones de datos se rechaza antes del cálculo.
- Las validaciones de topología son subcuadráticas por estructura y no recorren la topología completa para cada fila; el diseño se revisa con complejidad, sin sustituir el benchmark de P4.
- Evidencia separada: pruebas sintéticas, aceptación funcional de política, replay con datos reales y ejecución por consumidores. No marcar un nivel como completado por evidencia de otro.

T09 queda fuera de este plan hasta que el usuario indique continuar y estén satisfechos los gates aplicables.
