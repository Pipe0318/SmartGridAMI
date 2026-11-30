# Línea base monolítica

Grupo de control del experimento: un solo proceso, sin colas, sin reparto de carga y sin réplicas.

| Modo | Qué hace |
|---|---|
| `servidor` | Recibe datagramas por Ice (mismo contrato `IRecepcionDatagramas` que la distribuida), decodifica, clasifica y guarda en el mismo hilo, una transacción por mensaje. Expone `/api/estado`, `/api/eventos`, `/api/campo/reportes` y una consola web. |
| `anual` | Recorre el histórico completo con un solo hilo y calcula R7. |

```powershell
java -jar src/monolito-base/target/monolito-base-1.0.0.jar anual --datos datos --telemetria datos/telemetria_ami_piloto.csv --salida resultados/monolito
```

Para que la comparación mida la arquitectura y no otra cosa, comparte con la distribuida el decodificador R12, el catálogo de eventos, el SQL (`RepositorioAmi`), el motor del histórico y las fórmulas R7. Usa el mismo motor de base de datos (PostgreSQL 16).
