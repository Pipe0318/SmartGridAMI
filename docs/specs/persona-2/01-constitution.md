# Constitución técnica

## Principios no negociables

1. **Fidelidad al enunciado.** F1/F9 confirma la operación contextual de aproximadamente 800.000 Smart Meters, proyección de 2.000.000, cerca de 120 circuitos, miles de transformadores, telemetría periódica cada 30 o 60 segundos, y R1/R7/R11/R12/R13. Estas son magnitudes del sistema objetivo, no valores por defecto ni capacidad demostrada del prototipo. El enunciado también indica 15–25 millones de datagramas diarios; la coherencia de esa cifra con la frecuencia y población queda pendiente, sin explicación asumida.
2. **Separación arquitectónica.** El núcleo R7 contiene cálculo puro, sin acceso a red, base de datos, colas, workers ni dependencias de framework. El monolito lo ejecuta secuencialmente en un único proceso/nodo; la arquitectura distribuida decide partición, despacho, ejecución y consolidación conforme a su diseño. No crear un servicio central obligatorio de cálculo compartido.
3. **Propiedad.** Cambios propios en `src/simulador-ami/`, `src/analitica-comun/`, `scripts/datos/` y estas specs. No crear, modificar ni eliminar archivos fuera de esas rutas, incluso durante T00. Solo lectura de archivos externos para compatibilidad; solicitar a sus propietarios cualquier cambio común, sin ejecutarlo.
4. **Corrección antes de velocidad.** No sumar contadores acumulados, promediar porcentajes de pérdidas ni convertir faltantes en cero. No tratar residuales como evidencia concluyente de fraude. Toda unidad, ventana temporal, regla de calidad y tolerancia es explícita.
5. **Reproducibilidad.** Escenarios, semillas, versión de datos, política R7, versiones de código y condiciones experimentales quedan registrados. Mismo conjunto lógico de entrada para las dos arquitecturas. No ocultar pérdidas ni inflar throughput contando reintentos.
6. **Contratos antes de acoplamiento.** Java y ZeroC Ice son obligatorios (F3). Se reutilizan los contratos Slice y proxies acordados; versiones locales fijadas en T00 (Java 21, Ice 3.7.11); transporte, endpoints, event codes y formato histórico siguen pendientes. No sustituir Ice por HTTP/JSON ni crear contratos incompatibles.
7. **Procesamiento acotado.** Lectura por lotes/streaming, límites de concurrencia y colas locales acotadas donde corresponda al simulador; no cargar todo el año en RAM ni introducir infraestructura paralela dentro del baseline. Gestionar cierre, errores, contrapresión y recursos.
8. **Pruebas y evidencia.** Cada requisito implementado tiene aceptación verificable. No reportar pruebas, métricas o despliegues que no se ejecutaron. Mantener fixtures sintéticos claramente separados de los datos docentes.
9. **Seguridad y datos.** Solo destinos autorizados; configuración externa y secretos fuera de Git. No ejecutar cargas destructivas, escanear redes o subir datos reales a terceros sin autorización. Validar entradas, limitar tasas y no registrar credenciales.
10. **Transparencia IAG.** F1 p. 4 exige declaración de uso y prompts relevantes (Nivel 3). Registrar prompt, fecha, herramienta, cambios sugeridos/aceptados, revisión humana y pruebas.

## Gestión de cambios
Proponer cambio → identificar requisito y consumidor afectado → actualizar contrato y pruebas → aprobación del responsable → implementar → registrar evidencia. Toda regla provisional debe estar identificada y parametrizada cuando sea útil, no enterrada en constantes silenciosas.

## Contexto F9: escala y topología
Los números 800.000/2.000.000, 120 circuitos, miles de transformadores y la frecuencia de 30/60 segundos describen el sistema de la ciudad. Las tasas, población y duración del prototipo permanecen configurables y deben elegirse según recursos y escenarios experimentales; no se infieren hilos por medidor ni un objetivo de capacidad. La figura 1 es un ejemplo jerárquico de dos circuitos, cuatro transformadores con macromedidor y ocho Smart Meters, no el inventario real completo. La diferencia entre el tráfico teórico periódico y 15–25 millones diarios se registra en 02/03/10 para consulta, sin resolverla por conjetura.

## Definition of Done
- Código y tests dentro del alcance, compilación/lint/pruebas según stack real.
- Contratos aprobados y casos negativos y positivos propios; equivalencia entre arquitecturas como gate de integración externo compartido, sin implementar ni modificar consumidores.
- Carga real reproducible con manifiesto, conciliación y documentación; si no hay datos, requisito queda pendiente y no se declara completo.
- README con comandos exactos, configuración, reinicio/cierre y reproducción; evidencia con commit y configuración.
- Revisión humana y registro IAG. No quedan fallos críticos conocidos ocultos; cualquier limitación se documenta.

## Restricciones Java/Ice
- R7 es una biblioteca Java local sin dependencia Ice ni infraestructura; ambos consumidores comparten la misma versión del artefacto.
- El simulador gestiona concurrencia y ciclo de vida de executors y Communicator; no crea uno por medidor.
- No modificar archivos Slice compartidos sin coordinación. Compilar stubs con una versión compatible con el runtime. No declarar entrega confirmada por una invocación sin respuesta.

## Gate inicial obligatorio (F4)
T00 es la primera tarea de desarrollo: crear la estructura física y el build local de los módulos propios desde cero según 13. Antes de cerrar T00 no se implementan algoritmos R7, generación R12, parsers ni funcionalidades de otros integrantes. Se permiten únicamente configuración, paquetes, documentación, stubs de arranque y smoke tests necesarios para validar el esqueleto. F5 excluye la estructura global, manifests y documentación raíz, infraestructura y módulos ajenos, incluso placeholders. No hay excepción de escritura para T00. Si el equipo ya creó parte del árbol al ejecutar T00, conservarlo y completar únicamente faltantes. El DoD de T00 se verifica separadamente del DoD funcional.

## Precedencia de propiedad F6
Aplicar `14-ownership-handoffs.md` antes de cualquier tarea. P1 posee UML/QAW/documentación global de arquitectura; P3 posee monolito/dashboard; P4 posee backend distribuido, infra y tests/performance. P2 solo escribe en su lista positiva y entrega aportes. Los requisitos globales son contexto de integración, no trabajo de implementación P2. Diferenciar cierre local de gates externos. Las pruebas comparativas son responsabilidad de P4; todos colaboran en ejecución y análisis. No editar contratos globales, aun con coordinación: solicitar al dueño que haga el cambio.
