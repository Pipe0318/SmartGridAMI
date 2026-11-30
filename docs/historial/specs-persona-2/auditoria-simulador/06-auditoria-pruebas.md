# Auditoría de pruebas del simulador

## Ejecución solicitada

Comando ejecutado sin filtros: **mvn -f src/simulador-ami/pom.xml clean verify**.

| Plugin | Pruebas | Errores | Fallos | Omitidas |
|---|---:|---:|---:|---:|
| Surefire | 56 | 0 | 0 | 0 |
| Failsafe | 15 | 0 | 0 | 0 |
| **Total** | **71** | **0** | **0** | **0** |

Los XML de target/surefire-reports y target/failsafe-reports se revisaron. dependency:tree terminó BUILD SUCCESS. El JAR no contiene recursos de prueba o Slice generated. La prueba Ice usa TCP loopback real dentro del proceso de prueba con communicator de cliente y servidor distintos; no valida un deployment ni receptores externos.

## Revisión individual de las 56 pruebas Surefire

Las líneas son del archivo de prueba. “Aserción” resume el oráculo dominante; las limitaciones por suite se anotan al pie.

### BootstrapSmokeTest — 1

| Línea / método | Revisión |
|---|---|
| 10 generatedSliceTypesAreAvailableToTheTestBuild | Comprueba que bindings generados son accesibles en test compile/runtime. Útil para bootstrap, no demuestra que Slice productivo esté aprobado ni empaquetado. |

### ContractFixtureValidatorTest — 13

| Línea / método | Revisión |
|---|---|
| 29 acceptsNormalAndCriticalTelemetryFixtures | Acepta dos fixtures R12; forma/campos, solo propuesta local. |
| 41 acceptsFieldReportFixtureThroughSeparateLogicalShape | Valida shape separado de reportes, sin campos eléctricos ficticios. |
| 55 rejectsExistingInvalidFixturesForTheirExpectedReasons | Verifica fixture de fecha inválida y reporte huérfano con motivo esperado; caso de topología es fixture-level. |
| 71 requiresEveryR12FieldAndRejectsAdditionalPayloadFields | Comprueba exactamente siete claves y prohíbe extras; valida el esquema candidato. |
| 85 requiresExpectedJsonTypesForMeasurementsAndMetadata | Tipos JSON de medidas/metadatos, no conversión productiva de Slice. |
| 100 acceptsStrictLeapDayAndProvisionalNumericBoundaryValues | Comprueba calendario de año bisiesto y límites numéricos que son explícitamente provisionales. |
| 113 rejectsMalformedAndImpossibleTimestampsStrictly | Rechaza formatos/fechas no válidos del esquema. |
| 127 rejectsBlankControlledOrOverlongIdentifiers | Casos ID blank/control/longitud; no detecta sustitutos UTF-16 aislados (SIM-T09-01). |
| 146 rejectsInvalidMeasurementRangesAndNonFiniteValues | Rango y NaN/Inf a nivel JSON; no contradice que BigDecimal no los represente. Rangos son candidatos. |
| 168 validatesCandidateEventCatalogWithoutApplyingPendingThresholds | Catálogo de propuesta, evita fijar thresholds; no es catálogo oficial. |
| 182 enforcesCorrelationMetadataAndSourceKindConsistency | Comprueba metadata y clase de fuente en fixture. |
| 198 rejectsFieldReportsWithTelemetryFieldsOrInconsistentAssetKind | Mantiene reportes separados y coherencia de assetKind. |
| 216 rejectsUnexpectedFieldReportKind | Rechazo de clase de reporte no incluida en propuesta. |

### TopologySnapshotTest — 6

| Línea / método | Revisión |
|---|---|
| 23 indexesAllDeviceKindsAndReturnsCanonicalOrder | Busca por índice y orden canónico por ID; prueba representativa pequeña. |
| 46 rejectsDuplicateIdsWithinEachEntityType | Duplicado por tipo; coincide con namespace tipado actual. |
| 67 rejectsMissingParentAssociations | Rechaza transformador/circuito o relaciones jerárquicas ausentes. |
| 79 rejectsOrphanAndMismatchedR12EntityReferences | Rechaza Smart/Macro Meter huérfano o transformador R12 distinto. |
| 101 exposesImmutableIndexesAndAllowsTypedNamespacesToShareAnId | Comprueba vistas inmutables y decisión local de permitir el mismo texto en tipos distintos; sin contrato común esa decisión sigue pendiente. |
| 120 validatesIdentifiersWithoutChangingTheirRepresentation | Rechaza blank/control y preserva texto literal; no cubre Unicode malformado/normalización ni inventario. |

### TelemetryGeneratorTest — 9

| Línea / método | Revisión |
|---|---|
| 38 emitsSevenFieldSamplesForSmartAndMacroMetersFromValidatedTopology | Forma completa y referencias; buen test local, no valida receptor Slice aprobado. |
| 65 integratesThePreviousSamplePowerAsAConsistentZeroOrderHold | Oráculo independiente potencia constante × horas, verifica regla T10 para perfiles sin escenario transformador. |
| 82 sameSeedProfileAndCadenceProduceIdenticalSamplesAcrossRuns | Compara objetos por igualdad con perfil determinista. |
| 96 sourceCadencesChangeOnlyTheTimelineAndIntegratedEnergy | Contrasta 30/60 s y energía; adecuado para cadencia base, no cadencias extremas o zonas. |
| 116 perDeviceSeedsMakeOutputIndependentOfDeviceInvocationOrder | Cambia orden de invocación entre dos devices y compara cada secuencia. |
| 136 callerSuppliedProfilesCoverAllCategoriesWithoutBuiltInCurves | Verifica categorías y responsabilidad caller-owned; no valida curvas físicas. |
| 162 seedChangeAffectsOnlyValuesProducedByTheCallerProfile | Comprueba separación de campos temporales/identitarios frente a valores perfilados. |
| 181 rejectsDevicesMissingFromTheValidatedTopologyAndInvalidGenerationBounds | Rechaza IDs desconocidos/cadencia/cantidad inválida; faltan límites superiores temporales/magnitud. |
| 201 telemetryProjectionRejectsImpossibleCalendarTimestamps | Fecha imposible rechazada; no prueba DST fold/orden local. |

### T11ScenarioTest — 6

| Línea / método | Revisión |
|---|---|
| 35 programsCriticalEventsWithCallerCodesAndCoherentThresholdMeasurements | Comprueba códigos suministrados, umbrales y valores visibles; no comprueba energía posterior al cambio OVERLOAD (SIM-T11-01). |
| 61 outageSuppressesIntermediateReadingsAndHoldsEnergyAtConfiguredZeroPower | Prueba omisión de muestras y acumulado con 0 kW; no cubre potencia outage distinta de cero ni todos los bordes. |
| 79 scenarioOutputIsRepeatableAndEmptyPlanPreservesTheT10Sequence | Repetibilidad y equivalencia del plan vacío, con perfil sintético. |
| 103 rejectsThresholdInconsistencyOverlappingSchedulesAndDifferentSampleCounts | Rechazos negativos de thresholds/solapes/cantidad. |
| 124 createsSeparateFieldReportsForTheFourDocumentedExamples | Cuatro reportes separados, repetibilidad y ausencia de TelemetryReading. |
| 148 fieldReportGenerationValidatesTerminalAndKnownTransformerAssets | Rechaza terminal/transformador desconocido; no puede comprobar fusible/acometida sin inventario modelado. |

### SimulationRunnerTest — 6

| Línea / método | Revisión |
|---|---|
| 55 runsSmartMacroAndFieldTerminalStreamsAndReplaysEachSequenceDeterministically | Tipos de fuente, ordinals únicos, orden por stream y energía con suma independiente; no prueba dos streams de misma identidad. |
| 87 capsActiveAndQueuedStreamsAndBackpressuresWhenTheConsumerIsSlow | Latches hacen observable K activos + P pendientes y frenan la fuente; no depende solo de sleep. |
| 138 recordsHandlerFailureWithoutRetryingOrAbortingIndependentDevices | Fallo de handler, conteo y continuidad de otros streams sin retry. |
| 160 interruptionCancelsWorkAndClosesOwnedWorkerThreads | Interrupción controlada, terminación y flag restaurado; no obtiene summary parcial. |
| 197 validatesBoundsAndHandlesAnEmptyInputWithoutCreatingDeviceWork | Opciones inválidas y caso vacío. |
| 216 reportsSourceFailuresWithoutLosingIndependentStreams | Error de iterator por stream contado; no evalúa factory T14 que falla en coordinador. |

### T14RunConfigurationTest — 3

| Línea / método | Revisión |
|---|---|
| 12 parsesExternalBurstConfigurationAndSeparatesSimulatedFromWallDuration | Parse de Properties y BURST sin pacing, separa relojes. |
| 27 rejectsBurstWithPacingUnknownPropertiesAndInvalidDeviceCounts | Valida rechazo de claves desconocidas/conteos/pacing. |
| 51 failureProfileRequiresExplicitStableSelectorsAndCannotSynthesizeAcknowledgement | Selectores explícitos y prohíbe outcome ACK sintético. |

### T14SimulationRunExecutorTest — 5

| Línea / método | Revisión |
|---|---|
| 52 replaysCompleteTopologyFlowDeterministicallyAndAggregatesMetricsPastRingEviction | Integra topología, factories T10/T11, runner/adaptador falso; compara contenido replay/BURST, fórmula energética y métricas tras eviction. El oráculo TAMPER no expone el bug OVERLOAD. |
| 106 deterministicFailureSelectorProducesAmbiguousTimeoutWithoutRetryOrFalseAck | Selector kind/ID/secuencia produce timeout, no retry ni ACK falso; todo local/sintético. |
| 128 rejectsTopologyCountMismatchBeforeSelectingOrOpeningTransport | Evita abrir adapter si device counts no coinciden. |
| 145 generatesFreshRunIdentifiersWithoutChangingSeed | Separa runId del contenido seeded. |
| 153 cancellationClosesSelectedAdapterAndPreservesInterruptWithoutReturningACompletedManifest | Comprueba cierre y flag; el propio nombre/expectativa confirma ausencia de manifest parcial y deja AT-06 incompleto. |

### T14AttemptMetricsTest — 1

| Línea / método | Revisión |
|---|---|
| 16 lifetimeOutcomeMetricsRemainCompleteWhenTheRecentAttemptRingEvictsRecords | Los siete outcomes, suma de latencias, claves por dispositivo y eviction del ring; buen oráculo de agregados, no prueba alta contención. |

### TransportEmissionHandlerTest — 6

| Línea / método | Revisión |
|---|---|
| 33 derivesStableCorrelationAndOneBasedSequenceWithoutChangingPayload | Comprueba run/device/type/sequence y payload sin transformación. |
| 50 routesAcknowledgedEmissionAndClosesOwnedAdapterOnce | Camino ACK y cierre idempotente del adapter propiedad del handler. |
| 71 reportsDistinctRemoteRejectionTimeoutConnectionAndUnclassifiedReceiptWithoutRetry | Outcomes diferenciados y exactamente un send. |
| 83 rejectsMismatchedCorrelationInsteadOfCountingItAsAnAcknowledgement | Respuesta con ID distinto se clasifica protocolo, no ACK. |
| 98 recordsAdapterExceptionsAndBoundsRetainedHistory | Excepción del adapter, ring de tamaño limitado y eviction. |
| 123 preservesFieldReportAsSeparatePayloadAndRejectsInvalidConfiguration | Payload report separado y validación local de handler/configuración. |

## Revisión individual de las 15 pruebas Failsafe IceContractIT

Todas se ejecutan con el Slice candidato ubicado en src/test. El helper crea puerto loopback dinámico, dos communicators, evita collocation y el servant observa una conexión TCP.

| Línea / método | Revisión |
|---|---|
| 89 sendsEveryCandidateTelemetryEventAndPreservesAllR12AndCorrelationFields | R12 candidato serializado y recibido; prueba tipos/campos del Slice no aprobado. |
| 121 sendsIndependentFieldReportsAndPreservesAllReportAndCorrelationFields | Ruta distinta de reportes y metadata; no lo mezcla con telemetría. |
| 147 returnsProvisionalDuplicateRejectedAndRetryableReceiptsWithCorrelationId | Prueba enum/status de recibo propuesto; “retryable” no autoriza retries automáticos en producción. |
| 173 reportsServerUnavailableInsteadOfReturningAnIngestionReceipt | Servidor parado clasificado como conexión, sin ACK falso. |
| 182 reportsInvocationTimeoutWhenRemoteServantDoesNotReplyInTime | Timeout con servant bloqueado; evidencia RPC local y timeout configurado. |
| 205 transmitsControlledConcurrentRequestsAndClosesExecutor | Envíos concurrentes y cierre de ejecutor con comprobación de límite. |
| 236 t13RoutesRunnerTelemetryAndFieldReportsThroughSeparateLoopbackProxies | Camino runner→handler→dos proxies loopback, sin cruce de payloads. |
| 309 t13KeepsConcurrentDeviceSequenceAndCorrelatesEveryLoopbackResponse | Secuencia por streams y correlation ID en respuesta; no cubre streams duplicados. |
| 347 t13ClassifiesLoopbackTimeoutAsAmbiguousWithoutRetryOrFalseRejection | Timeout posterior a llegada al servidor: ambiguo, sin retry ni rechazo inventado. |
| 367 t13PreservesExplicitNegativeReceiptAndDoesNotRetry | Rechazo explícito y único intento. |
| 386 t13DoesNotConfirmReceiptWithoutAcknowledgementEvidence | Respuesta aceptada sin nivel ACK no se declara confirmada. |
| 403 t13RejectsReceiptCorrelatedToDifferentMessage | Correlación incorrecta rechazada como protocolo. |
| 420 t13ReportsUnavailableServerAsConnectionFailure | Conexión a servidor cerrado diferenciada de timeout/ACK. |
| 435 t13DoesNotInventAnEnumForUnknownCallerEventCodes | Código de evento desconocido no se fuerza a enum candidato; conserva la apertura contractual. |
| 449 t13CancellationWithBoundedInvocationTimeoutClosesClientCommunicator | Interrupción durante invocación con timeout finito, cierre de communicator y estado de interrupción. No prueba cancelación instantánea sin timeout. |

## Evaluación global de la suite

**Fortalezas:** aserciones concretas en vez de solo ausencia de excepción; fórmulas independientes para energía; negativas de IDs/rangos/fechas/config; latches para contrapresión y cancelación; assertion de no retry; correlación; fixture de campos; prueba TCP loopback real. Reportes Surefire/Failsafe coinciden con 71 sin omisiones.

**Falsos positivos/alcance:** los 13 tests ContractFixtureValidator prueban un esquema provisional en test scope, no validación productiva. IceContractIT prueba el wire candidate con dobles, no aprobación contractual ni backend. El test de overload observa el valor de evento pero omite acumulado siguiente. El test de cancelación considera éxito cerrar recursos pero no aporta conciliación. El test de timestamps solo cubre fecha imposible/UTC; no detecta retroceso DST.

**Casos negativos/carrera que faltan:** Unicode sustituto aislado; IDs normalizados equivalentes (si contrato los normaliza); streams duplicados; error en DeviceStreamFactory del coordinador; callback/source no cooperativos; Error; reentrada/cierre concurrente del handler; precisión/escala extrema y límite Instant; Last Gasp en primer/final ordinal, recuperación inmediata y outagePower no cero con múltiples muestras suprimidas; manifest parcial/contadores tras rechazo y cancelación. No se observó un caso de test basado exclusivamente en sleep; los timeouts de espera acotan latches/loopback, no constituyen medición de rendimiento.

La suite aporta evidencia local útil, pero no compensa SIM-T11-01 ni acredita contratos, inventario o integración de sistema.
