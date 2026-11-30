"""Experimentos de tiempo real: monolito base vs. arquitectura distribuida, en el mismo equipo.

Uso (desde la raiz del repo, con la imagen ya construida e infra/.env creado):
    python scripts/experimentos/tiempo_real.py carga notificacion falla
    python scripts/experimentos/tiempo_real.py carga --arquitecturas distribuida --repeticiones 1

Cada corrida deja un JSON en docs/resultados/tiempo-real/ y una fila en mediciones.csv.
Solo usa la libreria estandar de Python y el CLI de Docker.
"""
import argparse
import csv
import json
import os
import subprocess
import sys
import threading
import time
from datetime import datetime
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[2]
SALIDA = RAIZ / "docs" / "resultados" / "tiempo-real"
ARQ = {
    "monolito": {
        "compose": "infra/compose.monolito.yaml", "proyecto": "smartgrid-mono",
        "destino": "tcp -h monolito -p 10100", "victima": "monolito",
    },
    "distribuida": {
        "compose": "infra/compose.yaml", "proyecto": "smartgrid-ami",
        "destino": "tcp -h gateway -p 10000", "victima": "worker-ami-1",
    },
}
# la analitica no participa en el tiempo real: se apaga para no meter ruido
SERVICIOS = {
    "monolito": ["postgres", "monolito"],
    "distribuida": ["postgres", "postgres-replica", "rabbitmq", "inicializar", "almacenamiento", "worker-ami-1",
                    "worker-ami-2", "gateway", "cod"],
}
LIMPIAR = """
TRUNCATE ts.lecturas, ts.mensajes, ev.eventos, ev.reportes, ev.outbox, rel.cod_inbox;
UPDATE rel.ultimo_estado SET fecha_hora = NULL, estado_red = 'NORMAL', codigo = 'SIN_DATOS';
UPDATE rel.cod_estado SET fecha_hora = NULL, estado_red = 'NORMAL', codigo = 'SIN_DATOS';
CHECKPOINT;
"""


def ejecutar(orden, entrada=None, limite=600, revisar=True):
    r = subprocess.run(orden, cwd=RAIZ, input=entrada, capture_output=True, text=True, encoding="utf-8",
                       errors="replace", timeout=limite)
    if revisar and r.returncode != 0:
        raise RuntimeError(f"fallo: {' '.join(orden)}\n{r.stdout[-2000:]}\n{r.stderr[-2000:]}")
    return r.stdout


def compose(arq, *args, **kw):
    return ejecutar(["docker", "compose", "-f", ARQ[arq]["compose"], *args], **kw)


def sql(arq, consulta):
    return compose(arq, "exec", "-T", "postgres", "psql", "-v", "ON_ERROR_STOP=1", "-q", "-U", "ami", "-d", "ami",
                   "-At", entrada=consulta).strip()


class Muestreo(threading.Thread):
    """CPU y memoria de los contenedores de la arquitectura (sin el simulador) y del resto del equipo."""

    def __init__(self, proyecto):
        super().__init__(daemon=True)
        self.proyecto, self.parar, self.muestras = proyecto, threading.Event(), []

    def run(self):
        while not self.parar.is_set():
            texto = ejecutar(["docker", "stats", "--no-stream", "--format", "{{.Name}};{{.CPUPerc}};{{.MemUsage}}"],
                             revisar=False, limite=60)
            propio = ajeno = memoria = 0.0
            for linea in texto.splitlines():
                nombre, cpu, mem = linea.split(";")
                if "--" in cpu:        # contenedor detenido o arrancando
                    continue
                cpu = float(cpu.rstrip("%") or 0)
                usado = mem.split("/")[0].strip()
                factor = 1024 if "GiB" in usado else 1 / 1024 if "KiB" in usado else 1
                mib = float("".join(c for c in usado if c.isdigit() or c == ".") or 0) * factor
                if nombre.startswith(self.proyecto + "-") and "simulador" not in nombre:
                    propio += cpu
                    memoria += mib
                elif not nombre.startswith("smartgrid-"):
                    ajeno += cpu
            self.muestras.append((propio, memoria, ajeno))

    def resumen(self):
        self.parar.set()
        self.join(60)
        if not self.muestras:
            return {}
        n = len(self.muestras)
        return {"cpuMediaPct": round(sum(m[0] for m in self.muestras) / n, 1),
                "cpuPicoPct": round(max(m[0] for m in self.muestras), 1),
                "memoriaPicoMiB": round(max(m[1] for m in self.muestras)),
                "cpuOtrosContenedoresPct": round(sum(m[2] for m in self.muestras) / n, 1), "muestras": n}


def levantar(arq):
    otra = "distribuida" if arq == "monolito" else "monolito"
    compose(otra, "stop", revisar=False)
    compose(arq, "up", "-d", *SERVICIOS[arq])
    destino = ARQ[arq]["destino"]
    for intento in range(60):
        r = compose(arq, "run", "--rm", "-T", "simulador", "--destino", destino, "--datos", "/datos",
                    "--mensajes", "200", "--en-vuelo", "50", "--corrida", f"listo-{arq}-{int(time.time())}",
                    revisar=False, limite=200)
        if '"perdidos" : 0' in r:
            return
        time.sleep(3)
    raise RuntimeError(f"{arq} no quedo lista")


def corrida(arq, nombre, opciones, durante=None):
    """Corre una medicion; si Docker tropieza se reintenta una vez desde cero."""
    try:
        return medir(arq, nombre, opciones, durante)
    except (RuntimeError, subprocess.TimeoutExpired) as error:
        print(f"{nombre} {arq}: se repite ({str(error).splitlines()[0]})", flush=True)
        time.sleep(30)
        levantar(arq)
        return medir(arq, nombre, opciones, durante)


def medir(arq, nombre, opciones, durante=None):
    """Limpia la base, corre el simulador y junta las metricas del cliente con lo que quedo en la base."""
    sql(arq, LIMPIAR)
    etiqueta = f"{nombre}-{arq}"
    montaje = f"{SALIDA.as_posix()}:/salida"
    orden = ["docker", "compose", "-f", ARQ[arq]["compose"], "run", "--rm", "-T", "--user", "0", "-v", montaje,
             "simulador", "--destino", ARQ[arq]["destino"], "--datos", "/datos", "--corrida", etiqueta,
             "--salida", f"/salida/{etiqueta}.json", *opciones]
    muestreo = Muestreo(ARQ[arq]["proyecto"])
    muestreo.start()
    incidentes = []
    proceso = subprocess.Popen(orden, cwd=RAIZ, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True,
                               encoding="utf-8", errors="replace")
    hilo = None
    if durante:
        hilo = threading.Thread(target=durante, args=(proceso, incidentes), daemon=True)
        hilo.start()
    salida, _ = proceso.communicate(timeout=900)
    if hilo:
        hilo.join(120)
    recursos = muestreo.resumen()
    archivo = SALIDA / f"{etiqueta}.json"
    if proceso.returncode != 0 or not archivo.exists():
        raise RuntimeError(f"el simulador fallo en {etiqueta}:\n{salida[-3000:]}")
    informe = json.loads(archivo.read_text(encoding="utf-8"))

    pendientes = 0
    inicio_drenaje = time.time()
    if arq == "distribuida":
        for _ in range(180):
            pendientes = int(sql(arq, "SELECT (SELECT count(*) FROM ev.outbox WHERE NOT publicado) + "
                                      "(SELECT count(*) FROM ev.outbox) - (SELECT count(*) FROM rel.cod_inbox);"))
            if pendientes == 0:
                break
            time.sleep(1)
        informe["notificaciones"] = {
            "outbox": int(sql(arq, "SELECT count(*) FROM ev.outbox;")),
            "procesadasPorCod": int(sql(arq, "SELECT count(*) FROM rel.cod_inbox;")),
            "pendientesAlFinal": pendientes, "segundosDrenaje": round(time.time() - inicio_drenaje, 1)}
    informe["lecturasEnBase"] = int(sql(arq, f"SELECT count(*) FROM ts.lecturas WHERE id_mensaje LIKE '{etiqueta}-%';"))
    # ningun mensaje confirmado puede faltar en la base
    informe["confirmadosQueNoEstan"] = max(0, informe["persistidos"] + informe["duplicados"] - informe["lecturasEnBase"])
    informe["recursos"] = recursos
    informe["incidentes"] = incidentes
    informe["fecha"] = datetime.now().isoformat(timespec="seconds")
    archivo.write_text(json.dumps(informe, indent=1, ensure_ascii=False), encoding="utf-8")
    anotar(arq, nombre, informe)
    return informe


def anotar(arq, nombre, i):
    destino = SALIDA / "mediciones.csv"
    op = i.get("operadores", {})
    fila = {
        "escenario": nombre, "arquitectura": arq, "generados": i["generados"], "persistidos": i["persistidos"],
        "duplicados": i["duplicados"], "perdidos": i["perdidos"], "reintentos": i["reintentos"],
        "throughput": i["throughputConfirmado"], "exito_pct": i["tasaExitoPct"],
        "p50_ms": i["latencia"].get("p50Ms"), "p95_ms": i["latencia"].get("p95Ms"),
        "p99_ms": i["latencia"].get("p99Ms"), "max_ms": i["latencia"].get("maxMs"),
        "lecturas_en_base": i["lecturasEnBase"], "confirmados_que_no_estan": i["confirmadosQueNoEstan"],
        "cpu_media_pct": i["recursos"].get("cpuMediaPct"), "memoria_pico_mib": i["recursos"].get("memoriaPicoMiB"),
        "cpu_otros_pct": i["recursos"].get("cpuOtrosContenedoresPct"),
        "alarmas_enviadas": op.get("alarmasEnviadas"), "alarmas_vistas": op.get("alarmasDistintasVistas"),
        "notif_p50_ms": op.get("latencia", {}).get("p50Ms"), "notif_p95_ms": op.get("latencia", {}).get("p95Ms"),
        "notif_bajo_2s": op.get("fraccionBajo2s"),
    }
    nuevo = not destino.exists()
    with destino.open("a", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=fila.keys())
        if nuevo:
            w.writeheader()
        w.writerow(fila)
    print(f"{nombre:>22} {arq:<12} {i['throughputConfirmado']:>9} msg/s  p95 {fila['p95_ms']} ms  "
          f"exito {i['tasaExitoPct']} %  perdidos {i['perdidos']}", flush=True)


def calentar(arq):
    corrida(arq, "calentamiento", ["--segundos", "20", "--tasa", "1000", "--en-vuelo", "2000"])


def carga(arqs, reps):
    niveles = [500, 1000, 2000, 4000, 8000]
    for arq in arqs:
        levantar(arq)
        calentar(arq)
        for rep in range(1, reps + 1):
            for tasa in niveles:
                corrida(arq, f"carga-{tasa}-r{rep}", ["--segundos", "20", "--tasa", str(tasa), "--en-vuelo", "4000"])
            corrida(arq, f"rafaga-max-r{rep}", ["--mensajes", "60000", "--segundos", "0", "--en-vuelo", "2000"])


def notificacion(arqs, reps):
    for arq in arqs:
        levantar(arq)
        calentar(arq)
        extra = (["--operadores", "30", "--cod", "http://cod:8080", "--ws", "ws://cod:8081/ws"]
                 if arq == "distribuida" else ["--operadores", "30", "--sondeo", "http://monolito:8100"])
        for rep in range(1, reps + 1):
            for tasa in (200, 1000, 2000):
                corrida(arq, f"notif-{tasa}-r{rep}",
                        ["--segundos", "30", "--tasa", str(tasa), "--en-vuelo", "4000", *extra])


def tumbar(arq, servicio, a_los, durante):
    """Mata un contenedor (SIGKILL) mientras hay carga y lo vuelve a encender despues."""
    def accion(proceso, incidentes):
        time.sleep(a_los)
        t0 = datetime.now()
        compose(arq, "kill", servicio)
        incidentes.append({"accion": "kill", "servicio": servicio, "hora": t0.isoformat(timespec="milliseconds"),
                           "epochMs": int(t0.timestamp() * 1000)})
        time.sleep(durante)
        # "docker compose start" vuelve a esperar las dependencias y alarga la caida
        ejecutar(["docker", "start", f"{ARQ[arq]['proyecto']}-{servicio}-1"])
        t1 = datetime.now()
        incidentes.append({"accion": "start", "servicio": servicio, "hora": t1.isoformat(timespec="milliseconds"),
                           "epochMs": int(t1.timestamp() * 1000)})
    return accion


def falla(arqs, reps):
    opciones = ["--segundos", "45", "--tasa", "1000", "--en-vuelo", "4000", "--reintentos", "5"]
    for arq in arqs:
        levantar(arq)
        calentar(arq)
        for rep in range(1, reps + 1):
            casos = [("falla-ingesta", ARQ[arq]["victima"])]
            if arq == "distribuida":
                casos += [("falla-broker", "rabbitmq"), ("falla-persistencia", "almacenamiento")]
            for nombre, servicio in casos:
                desde = datetime.now().astimezone().isoformat(timespec="seconds")
                informe = corrida(arq, f"{nombre}-r{rep}", opciones, tumbar(arq, servicio, 15, 15))
                if arq == "distribuida":
                    registro = compose(arq, "logs", "--no-log-prefix", "--timestamps", "--since", desde, "gateway")
                    informe["registroGateway"] = [l for l in registro.splitlines() if "Gateway:" in l]
                    (SALIDA / f"{nombre}-r{rep}-{arq}.json").write_text(
                        json.dumps(informe, indent=1, ensure_ascii=False), encoding="utf-8")
                time.sleep(10)
                levantar(arq)


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("experimentos", nargs="+", choices=["carga", "notificacion", "falla"])
    p.add_argument("--arquitecturas", nargs="+", default=["monolito", "distribuida"], choices=list(ARQ))
    p.add_argument("--repeticiones", type=int, default=3)
    a = p.parse_args()
    SALIDA.mkdir(parents=True, exist_ok=True)
    os.environ["MSYS_NO_PATHCONV"] = "1"
    entorno = ejecutar(["docker", "info", "--format", "{{.ServerVersion}};{{.NCPU}};{{.MemTotal}};{{.OperatingSystem}}"])
    (SALIDA / "entorno.txt").write_text(entorno, encoding="utf-8")
    for nombre in a.experimentos:
        {"carga": carga, "notificacion": notificacion, "falla": falla}[nombre](a.arquitecturas, a.repeticiones)
    print("listo", file=sys.stderr)
