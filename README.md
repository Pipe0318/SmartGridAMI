# Smart Grid AMI

Proyecto final de Ingeniería de Software IV (2026-2) · Universidad Icesi.

**Equipo:** Santiago Flórez Solarte · Juan Felipe Zuñiga · Juan Pablo Cubillos

El sistema recibe la telemetría de medidores inteligentes y macromedidores, clasifica los eventos, muestra el estado de la red a los operadores del COD en tiempo real y calcula el balance energético mensual (pérdidas no técnicas) sobre un año de datos. Está implementado dos veces:

| | Línea base monolítica | Arquitectura distribuida refinada |
|---|---|---|
| Carpeta | [src/monolito-base](src/monolito-base) | [src/arquitectura-distribuida](src/arquitectura-distribuida) |
| Procesos | 1 + base de datos | un proceso por nodo del diagrama de despliegue |
| Ingesta | directa y síncrona, una transacción por datagrama | gateway → cola acotada + pool de hilos → C4 con commit por lotes |
| Notificación | la consola consulta cada 2 s | outbox → RabbitMQ → inbox → Observer por WebSocket |
| Cálculo anual | un hilo, en orden | C8 reparte particiones a N workers |

El [informe de arquitectura](docs/Informe%20Arquitectura%20SmartGrid%20AMI.pdf) tiene los drivers, escenarios QAW, patrones, vistas UML y resultados.

## Estructura

```
src/comun                    contrato Slice (SmartGrid.ice) y dominio compartido (R12, catálogo, topología, SQL)
src/analitica-comun          fórmulas R7 y motor que recorre el histórico (lo usan las dos arquitecturas)
src/monolito-base            línea base
src/arquitectura-distribuida distribuida (gateway, worker-ami, almacenamiento, cod, analitica, api-externa) y webs
src/simulador-ami            simulador concurrente de medidores, macromedidores, operadores y terminales
infra/                       Docker Compose, Caddy, réplica de PostgreSQL
scripts/                     compilar, preparar, traer datos y experimentos
docs/                        informe, diagramas exportados y resultados medidos
model/                       archivos de Visual Paradigm
```

## Requisitos

- JDK 21 o superior, Maven 3.9 y [ZeroC Ice 3.7.11](https://zeroc.com/downloads/ice) (`slice2java` en el PATH)
- Docker Desktop con Compose
- Python 3.10+ (solo para experimentos e informe)
- Acceso SSH al servidor del curso, solo si se va a usar el dataset real

Todos los comandos son desde la raíz del repositorio, en PowerShell.

## 1. Compilar y probar

```powershell
.\scripts\compilar.ps1
```

Genera los jar en `src\*\target` y corre las pruebas. Si Maven usa un Java viejo, apuntar `JAVA_HOME` a un JDK 21 o superior.

## 2. Claves y datos

```powershell
.\scripts\preparar.ps1
```

Crea `infra\.env` con claves aleatorias (no se versiona). La clave de todos los usuarios de demostración es `AMI_CLAVE_DEMO`.

El dataset del curso pesa 47 GB y **no se baja**. Este script trae los CSV de topología y una muestra del comienzo de la telemetría a `datos\` (requiere llave SSH registrada en el servidor):

```powershell
.\scripts\obtener-datos.ps1 -MuestraMB 64
```

## 3. Levantar la distribuida

```powershell
docker compose -f infra/compose.yaml up -d --build
```

| Qué | Dirección |
|---|---|
| Cliente web del COD (C14) | https://localhost:8443 |
| Aplicación de cuadrilla (C15) | https://localhost:8443/campo/ |
| API externa (contrato OpenAPI) | https://localhost:8443/api/externa/v1/openapi.json |
| Gateway AMI (Ice) | `tcp -h 127.0.0.1 -p 10000` |
| Consola de RabbitMQ | http://localhost:15672 |

El HTTPS usa una autoridad interna de Caddy, así que el navegador va a advertir la primera vez. Para quitar la advertencia se puede sacar el certificado raíz y marcarlo como de confianza en el equipo:

```powershell
docker compose -f infra/compose.yaml cp https:/ca/root.crt caddy-root.crt
```

Usuarios de demostración:

| Usuario | Rol | Qué puede hacer |
|---|---|---|
| `admin` | Administrador | usuarios, roles, asignaciones |
| `analista` | Analista de pérdidas | balances y recalcular el año |
| `op01` … `op30` | Ingeniero operador | solo sus zonas y circuitos |
| `despacho` | Despachador | toda la red |
| `cuad01` … `cuad05` | Cuadrilla | reportar desde la app de campo |
| `ciudadano`, `empresa` | Externos | historial de sus propios medidores |
| `creg`, `sspd` | Reguladores | indicadores e historial |

## 4. Simular dispositivos

```powershell
docker compose -f infra/compose.yaml run --rm simulador --destino "tcp -h gateway -p 10000" --datos /datos --segundos 60 --tasa 500 --operadores 30 --cod http://cod:8080 --ws ws://cod:8081/ws --terminales 3 --campo http://worker-ami-1:8091
```

Mientras corre se ve el mapa cambiando en el cliente web. El simulador imprime throughput, latencias, mensajes perdidos y la latencia con la que las alarmas llegaron a los 30 operadores.

Opciones principales: `--tasa`, `--segundos`, `--mensajes` (ráfaga fija), `--en-vuelo`, `--criticos`, `--reintentos`, `--sondeo` (para el monolito).

## 5. Levantar el monolito

```powershell
docker compose -f infra/compose.monolito.yaml up -d --build
```

```powershell
docker compose -f infra/compose.monolito.yaml run --rm simulador --destino "tcp -h monolito -p 10100" --datos /datos --segundos 60 --tasa 500 --operadores 30 --sondeo http://monolito:8100
```

Consola: http://localhost:8100. Para una comparación justa conviene detener una arquitectura antes de medir la otra (`docker compose -f ... stop`).

## 6. Cargar y procesar el año de datos

**En el equipo (con la muestra):** entrar como `analista`, pestaña *Balances*, *Recalcular año*. C8 reparte la muestra entre los workers analíticos. Antes de recalcular, C9 muestra los resultados del año completo que están en [docs/resultados/anual](docs/resultados/anual). Para cargar consumo y calidad en la base (lo que sirve la API externa):

```powershell
docker compose -f infra/compose.yaml run --rm inicializar
```

**En el servidor, con los 47 GB** (el dataset se usa en solo lectura):

```bash
# desde el equipo, copiar jar y scripts
ssh swarch@10.147.20.65 'mkdir -p ~/ami_entrega_final/{lib,scripts,logs,resultados}'
scp src/*/target/monolito-base-1.0.0.jar src/*/target/arquitectura-distribuida-1.0.0.jar swarch@10.147.20.65:ami_entrega_final/lib/
scp scripts/experimentos/anual/*.sh swarch@10.147.20.65:ami_entrega_final/scripts/
```

```bash
# en el servidor (necesita Java 21; si no está, dejar un JRE 21 portable en ~/ami_entrega_final/jre)
cd ~/ami_entrega_final/scripts
bash correr.sh demo-mono mono 1 local 0          # monolito, año completo (~10 min)
bash correr.sh demo-dist dist 4 remoto 0         # distribuida con 4 workers (~8 min)
bash correr.sh demo-corto dist 4 remoto 4294967296   # solo 4 GiB, para mostrar en vivo (segundos)
```

Cada corrida deja sus CSV y un `resumen.json` (con la comparación contra `balance_mensual_referencia.csv`) en `~/ami_entrega_final/resultados/anual/<nombre>/`.

## 7. Reproducir los experimentos

```powershell
python scripts/experimentos/tiempo_real.py carga notificacion falla
```

```powershell
python scripts/experimentos/api_externa.py
```

En el servidor: `nohup bash plan.sh > ../logs/plan.log 2>&1 &`.

Los resultados quedan en `docs/resultados/`. El informe se vuelve a generar con:

```powershell
python scripts/informe/generar.py
```

## Guion corto para la sustentación

1. Levantar la distribuida y abrir el COD con `op01` y con `admin`.
2. Correr el simulador con 500 datagramas por segundo y mostrar el mapa en vivo.
3. Reportar un "fusible primario fundido" desde `/campo/` con `cuad01`.
4. A mitad de la carga: `docker compose -f infra/compose.yaml kill worker-ami-1`, mostrar el log del gateway y que no se pierde nada. Luego `start`.
5. Entrar como `analista`, recalcular y filtrar los transformadores críticos.
6. Repetir la carga contra el monolito y comparar.

## Apagar

```powershell
docker compose -f infra/compose.yaml down
```

Con `-v` también se borran los datos de las bases.
