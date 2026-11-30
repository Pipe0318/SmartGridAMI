# Simulador AMI

Genera la carga contra cualquiera de las dos arquitecturas.

- 640 medidores inteligentes y 80 macromedidores (la topología del piloto), emitiendo concurrentemente tramas R12: `meter_id,transformer_id,timestamp,voltage_rms,active_power,cumulative_kwh,event_code`.
- Eventos críticos con la fracción que se pida: caída de tensión (`VOLTAGE_SAG`), sobrecarga (`OVERLOAD`), `LAST_GASP` y manipulación (`TAMPER`).
- Terminales de cuadrilla que reportan por REST (`--terminales`).
- 30 operadores que escuchan el mapa por WebSocket (distribuida) o consultan cada 2 s (`--sondeo`, monolito), para medir la latencia de notificación.
- Reintentos con espera exponencial; la política es la misma contra ambas arquitecturas.

```powershell
java -jar src/simulador-ami/target/simulador-ami-1.0.0.jar --destino "tcp -h 127.0.0.1 -p 10000" --datos datos --segundos 30 --tasa 500
```

La salida (`--salida metricas.json`) trae: generados, persistidos, duplicados, rechazados, perdidos, reintentos, throughput, latencias p50/p95/p99, confirmados por segundo y la latencia de notificación.
