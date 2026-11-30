# Plan de remediación recomendado

Este plan no es implementación. Ordena los cambios y decisiones que deberían resolverse en sesiones posteriores, sin modificar código, pruebas, POM, Slice o módulos ajenos durante esta auditoría.

## Prioridad 0 — corregir consistencia funcional local

1. **SIM-T11-01 — overload y acumulador.** Acordar semántica de potencia de evento y aplicar la potencia efectiva antes del estado acumulador o cambiar explícitamente el modelo. Añadir oráculo independiente con potencia base 2 kW, evento 8 kW, intervalo posterior 1 h y verificar E=10 kWh si el evento se retiene. Verificar también energía antes, en evento y después. No fijar unidad oficial sin aprobación contractual.

## Prioridad 1 — cerrar semántica de corrida y tiempo

2. **SIM-T12-01 — cancelación conciliable.** Definir contadores ofrecidos/generados/intentados/completados/fallidos/no ofrecidos para una fuente lazy cancelada. Proponer RunManifest parcial/status CANCELLED o excepción con snapshot, garantizando cierre de adapter y pool. Alinear la definición con AT-06 antes de cerrar.
3. **SIM-T10-01 — timestamp y zona.** P1/P3/P4 deben aprobar formato de campo R12, zona y semántica DST. Mantener conversión reversible con UTC/offset/epoch o restringir zonas de forma explícita. Añadir pruebas de la hora repetida y salto horario.
4. **Revalidar T11 en fronteras Last Gasp.** Probar ordinal inicial, recuperación inmediata, outagePower no cero, ordinal final y agenda 0/1. Confirmar que la energía cubre cada intervalo aunque no se envíe la lectura intermedia.

## Prioridad 2 — endurecer contratos de API local

5. **SIM-T09-01 — Unicode en IDs.** Rechazar sustitutos aislados antes de índices, hash y messageId. Añadir caso negativo que compare IDs distintos y corrobore bytes/semilla/messageId. Esperar el alfabeto/normalización oficial antes de ampliar otras reglas.
6. **SIM-T12-02 — identidad única de stream.** Rechazar duplicados (SourceKind, EntityId) en el runner o hacer explícita y comprobable la precondición del API. Prueba concurrente que demuestre ausencia de IDs repetidos y orden total por dispositivo.
7. **SIM-T13-01 — dependencia Ice.** Mantener dependencias Slice/adapter proposal en tests y revisar mover Ice a test scope mientras no haya uso productivo; si el diseño aprobado requiere Ice en producción, introducirlo en un adapter/módulo explícito.
8. **SIM-T14-01 — provenance de replay.** Decidir si el requisito es reproducibilidad condicional o reconstrucción autónoma. Para la segunda, registrar versión/hash de topología, plan y factory/perfil, semilla, configuración, versión del simulador y referencia a artefactos conservados. No etiquetar como bug mientras se mantenga la limitación documentada.

## Prioridad 3 — integración y aceptación externa

9. Obtener Slice/códigos/unidades/zona/ACK/retry/endpoints aprobados por los responsables; migrar propuesta test-only a adapter productivo sin llevar bindings candidatos al artifact antes de aprobación.
10. Ejecutar integración del emisor P2 contra receptores P3/P4 reales en ambos estilos arquitectónicos; capturar correlation IDs, estados observados y evidencia sin inferir persistencia de ACK.
11. Entregar/recibir dataset y diccionario B04 para verificar IDs/topología reales y fixtures anuales. Su ausencia no debe paralizar tareas locales independientes.
12. Coordinar AT-21/22 con P4 bajo hardware, red, carga y duración documentados; no crear comparativa atribuida a esta auditoría.

## Orden de cierre propuesto

- Corregir y revisar SIM-T11-01; recalcular suite local solicitada.
- Resolver decisiones SDD para timestamp, cancelación y precondiciones replay.
- Endurecer tests límites sin modificar o debilitar aserciones existentes.
- Verificar JAR/POM tras separar el adapter y Slice definitivo.
- Mantener el gate integral abierto hasta evidencia externa, con estados locales separados.
- No iniciar T15 desde esta auditoría.
