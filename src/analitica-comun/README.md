# Analítica común (R7)

La usan el monolito y la distribuida, así los dos calculan exactamente lo mismo y la diferencia medida es solo de arquitectura.

- `r7`: dominio y fórmulas. Balance por transformador y circuito, calidad y cobertura de los datos, y clasificación.
- `anual`: motor que recorre el CSV de 47 GB por particiones (`AgregadorTelemetria`), une los resúmenes (`ResumenAnual`), arma el balance (`CalculadoraBalanceAnual`), exporta los CSV y compara contra la referencia del curso.

## Cómo se calcula

- Energía de un dispositivo en el mes = última lectura del contador acumulado − primera. Si el contador baja (reset), se suman solo las subidas y queda marcado.
- Pérdida(T, mes) = E macromedidor(T, mes) − Σ E medidores(T, mes). El porcentaje es sobre la energía del macromedidor.
- Un transformador/mes solo se evalúa con cobertura ≥ 95 % (lecturas cada 30 s).
- Clasificación: pérdida ≥ 10 % es `WATCH` el primer mes y `CRITICAL` si se repite el mes siguiente. Las pérdidas técnicas del piloto están entre 3 % y 4 %.

Una línea pertenece a la partición donde cae su primer byte; por eso partir el archivo no duplica ni pierde filas (hay una prueba para esto).
