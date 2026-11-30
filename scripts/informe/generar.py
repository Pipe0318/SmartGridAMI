"""Arma el informe: calcula tablas y graficas a partir de docs/resultados y lo imprime a PDF.

    python scripts/informe/generar.py            (necesita matplotlib y Chrome o Edge)
"""
import csv
import json
import re
import shutil
import statistics
import subprocess
import sys
from collections import defaultdict
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402

RAIZ = Path(__file__).resolve().parents[2]
RES = RAIZ / "docs" / "resultados"
TR = RES / "tiempo-real"
ANUAL = RES / "anual"
GRAF = RES / "graficas"
INFORME = RAIZ / "docs" / "informe"
PDF = RAIZ / "docs" / "Informe Arquitectura SmartGrid AMI.pdf"

COLOR = {"monolito": "#c4571c", "distribuida": "#1d5fa7"}
NOMBRE = {"monolito": "Monolito base", "distribuida": "Distribuida"}
MESES = ["Ene", "Feb", "Mar", "Abr", "May", "Jun", "Jul", "Ago", "Sep", "Oct", "Nov", "Dic"]
plt.rcParams.update({"font.size": 9, "axes.spines.top": False, "axes.spines.right": False,
                     "axes.grid": True, "grid.alpha": 0.3, "figure.dpi": 100, "savefig.dpi": 200})


def num(v, dec=0):
    """Formato colombiano: punto de miles y coma decimal."""
    if v is None or v == "":
        return "—"
    texto = f"{float(v):,.{dec}f}"
    return texto.replace(",", "·").replace(".", ",").replace("·", ".")


def tabla(encabezado, filas, clase="datos"):
    cab = "".join(f"<th>{c}</th>" for c in encabezado)
    cuerpo = "".join("<tr>" + "".join(f"<td>{c}</td>" for c in f) + "</tr>" for f in filas)
    return f'<table class="{clase}"><thead><tr>{cab}</tr></thead><tbody>{cuerpo}</tbody></table>'


def guardar(fig, nombre):
    GRAF.mkdir(parents=True, exist_ok=True)
    fig.tight_layout()
    fig.savefig(GRAF / f"{nombre}.png")
    plt.close(fig)


def leer_csv(ruta):
    with ruta.open(encoding="utf-8-sig", newline="") as f:
        return list(csv.DictReader(f))


def media(valores):
    v = [float(x) for x in valores if x not in (None, "", "None")]
    return statistics.mean(v) if v else None


def extremos(valores):
    v = [float(x) for x in valores if x not in (None, "", "None")]
    return (min(v), max(v)) if v else (None, None)


# ---------------------------------------------------------------- tiempo real
def tiempo_real(v):
    filas = leer_csv(TR / "mediciones.csv")
    ultimas = {(f["escenario"], f["arquitectura"]): f for f in filas}   # si se repitio, vale la ultima
    grupos = defaultdict(list)
    for (escenario, arq), f in ultimas.items():
        grupos[(re.sub(r"-r\d+$", "", escenario), arq)].append(f)

    def col(esc, arq, campo):
        return [f[campo] for f in grupos.get((esc, arq), [])]

    niveles = sorted({int(e.split("-")[1]) for e, _ in grupos if e.startswith("carga-")})
    salida = []
    for escenario, etiqueta in [(f"carga-{n}", f"{num(n)}/s") for n in niveles] + [("rafaga-max", "Ráfaga 60.000")]:
        for arq in COLOR:
            t = col(escenario, arq, "throughput")
            if not t:
                continue
            lo, hi = extremos(t)
            salida.append([etiqueta, NOMBRE[arq], len(t), f"{num(media(t))} <small>({num(lo)}–{num(hi)})</small>",
                           num(media(col(escenario, arq, "p50_ms"))), num(media(col(escenario, arq, "p95_ms"))),
                           num(media(col(escenario, arq, "p99_ms"))), num(media(col(escenario, arq, "exito_pct")), 2),
                           num(sum(int(x) for x in col(escenario, arq, "perdidos"))),
                           num(sum(int(x) for x in col(escenario, arq, "confirmados_que_no_estan")))])
    v["tabla_carga"] = tabla(["Carga ofrecida", "Arquitectura", "n", "Throughput msg/s (mín–máx)", "p50 ms", "p95 ms",
                              "p99 ms", "Éxito %", "Perdidos", "Confirmados ausentes"], salida)

    for campo, titulo, nombre in [("throughput", "Datagramas confirmados por segundo", "carga-throughput"),
                                  ("p95_ms", "Latencia p95 (ms)", "carga-latencia")]:
        fig, ax = plt.subplots(figsize=(6.4, 3.2))
        for arq in COLOR:
            ys = [media(col(f"carga-{n}", arq, campo)) for n in niveles]
            rangos = [extremos(col(f"carga-{n}", arq, campo)) for n in niveles]
            errores = [[y - r[0] for y, r in zip(ys, rangos)], [r[1] - y for y, r in zip(ys, rangos)]]
            ax.errorbar(niveles, ys, yerr=errores, marker="o", capsize=3, color=COLOR[arq], label=NOMBRE[arq])
        if campo == "throughput":
            ax.plot(niveles, niveles, ls="--", color="#888", lw=1, label="Carga ofrecida")
        ax.set_xscale("log", base=2)
        ax.set_xticks(niveles, [num(n) for n in niveles])
        if campo == "throughput":
            ax.set_yscale("log", base=2)
            ax.set_yticks(niveles, [num(n) for n in niveles])
        ax.set_xlabel("Datagramas por segundo ofrecidos")
        ax.set_ylabel(titulo)
        ax.set_ylim(bottom=None if campo == "throughput" else 0)
        ax.legend(frameon=False)
        guardar(fig, nombre)

    for arq in COLOR:
        v[f"max_{arq}"] = num(media(col("rafaga-max", arq, "throughput")))
        v[f"p95_1000_{arq}"] = num(media(col("carga-1000", arq, "p95_ms")))
        v[f"thr_1000_{arq}"] = num(media(col("carga-1000", arq, "throughput")))
        v[f"p95_500_{arq}"] = num(media(col("carga-500", arq, "p95_ms")))
    mm, md = media(col("rafaga-max", "monolito", "throughput")), media(col("rafaga-max", "distribuida", "throughput"))
    v["veces_rafaga"] = num(md / mm, 2) if mm and md else "—"

    # recursos
    recursos = []
    for arq in COLOR:
        todas = [f for (e, a), g in grupos.items() if a == arq and e.startswith("carga-") for f in g]
        recursos.append([NOMBRE[arq], num(media(f["cpu_media_pct"] for f in todas)),
                         num(media(f["memoria_pico_mib"] for f in todas)),
                         num(media(f["cpu_otros_pct"] for f in todas))])
        v[f"mem_{arq}"] = recursos[-1][2]
        v[f"cpu_{arq}"] = recursos[-1][1]
        v[f"cpu_otros_{arq}"] = recursos[-1][3]
    v["tabla_recursos"] = tabla(["Arquitectura", "CPU media % (100 = 1 hilo)", "Memoria pico MiB",
                                 "CPU de contenedores ajenos %"], recursos)

    # notificacion
    salida, series = [], defaultdict(dict)
    tasas = sorted({int(e.split("-")[1]) for e, _ in grupos if e.startswith("notif-")})
    for tasa in tasas:
        for arq in COLOR:
            e = f"notif-{tasa}"
            if (e, arq) not in grupos:
                continue
            enviadas = sum(int(x) for x in col(e, arq, "alarmas_enviadas"))
            vistas = sum(int(x) for x in col(e, arq, "alarmas_vistas"))
            p50, p95 = media(col(e, arq, "notif_p50_ms")), media(col(e, arq, "notif_p95_ms"))
            bajo = media(col(e, arq, "notif_bajo_2s"))
            series[arq][tasa] = (p50, p95)
            salida.append([f"{num(tasa)}/s", NOMBRE[arq] + (" (sondeo 2 s)" if arq == "monolito" else " (WebSocket)"),
                           num(p50), num(p95), num(100 * bajo, 1), f"{num(vistas)} / {num(enviadas)}"])
            v[f"notif_{tasa}_{arq}_p50"] = num(p50)
            v[f"notif_{tasa}_{arq}_p95"] = num(p95)
            v[f"notif_{tasa}_{arq}_bajo2"] = num(100 * bajo, 1)
            v[f"notif_{tasa}_{arq}_vistas"] = f"{num(vistas)} de {num(enviadas)}"
            por_corrida = [float(x) for x in col(e, arq, "notif_bajo_2s")]
            v[f"notif_{tasa}_{arq}_bajo2_min"] = num(100 * min(por_corrida), 1)
            v[f"notif_{tasa}_{arq}_cumplen"] = f"{sum(x >= 0.95 for x in por_corrida)} de {len(por_corrida)}"
    for arq in COLOR:
        corridas = [json.loads(p.read_text(encoding="utf-8")) for p in sorted(TR.glob(f"carga-1000-r*-{arq}.json"))]
        v[f"qaw1_{arq}_bajo10"] = num(100 * min(c["fraccionBajo10s"] for c in corridas), 1)
    for arq in COLOR:
        otros_carga = [f["cpu_otros_pct"] for (e, a), g in grupos.items() if e.startswith(("carga", "rafaga")) for f in g]
        otros_resto = [f["cpu_otros_pct"] for (e, a), g in grupos.items() if e.startswith(("notif", "falla")) for f in g]
    v["otros_carga"], v["otros_resto"] = num(media(otros_carga)), num(media(otros_resto))
    v["tabla_notificacion"] = tabla(["Carga", "Arquitectura", "p50 ms", "p95 ms", "≤ 2 s %",
                                     "Alarmas vistas / enviadas"], salida)
    fig, ax = plt.subplots(figsize=(6.4, 3.0))
    ancho = 0.38
    for i, arq in enumerate(COLOR):
        xs = [k + (i - 0.5) * ancho for k in range(len(tasas))]
        ax.bar(xs, [series[arq][t][1] for t in tasas], ancho, color=COLOR[arq], label=f"{NOMBRE[arq]} p95")
        ax.scatter(xs, [series[arq][t][0] for t in tasas], color="black", marker="_", s=300, zorder=3,
                   label="p50" if i == 0 else None)
    ax.axhline(2000, ls="--", color="#b3261e", lw=1, label="Meta QAW-3 (2 s)")
    ax.set_xticks(range(len(tasas)), [f"{num(t)}/s" for t in tasas])
    ax.set_ylabel("Latencia de notificación (ms)")
    ax.legend(frameon=False, fontsize=8)
    guardar(fig, "notificacion")

    fallas(v, grupos)


def fallas(v, grupos):
    casos = [("falla-ingesta", "Cae un worker de ingesta / el monolito"), ("falla-broker", "Cae RabbitMQ"),
             ("falla-persistencia", "Cae el servicio de persistencia (C4)")]
    salida = []
    for clave, titulo in casos:
        for arq in COLOR:
            corridas = [json.loads(p.read_text(encoding="utf-8")) for p in sorted(TR.glob(f"{clave}-r*-{arq}.json"))]
            if not corridas:
                continue
            gen = sum(c["generados"] for c in corridas)
            per = sum(c["perdidos"] for c in corridas)
            aus = sum(c["confirmadosQueNoEstan"] for c in corridas)
            rein = sum(c["reintentos"] for c in corridas)
            huecos = [hueco(c) for c in corridas]
            notif = ""
            if arq == "distribuida":
                outbox = sum(c["notificaciones"]["outbox"] for c in corridas)
                procesadas = sum(c["notificaciones"]["procesadasPorCod"] for c in corridas)
                notif = f"{num(procesadas)} / {num(outbox)}"
                v[f"{clave}_notif"] = notif
            salida.append([titulo, NOMBRE[arq], len(corridas), num(gen), num(per), num(100 * per / gen, 2),
                           num(aus), num(rein), num(max(huecos)), notif or "no aplica"])
            v[f"{clave}_{arq}_perdidos"] = num(per)
            v[f"{clave}_{arq}_perdidos_pct"] = num(100 * per / gen, 2)
            v[f"{clave}_{arq}_hueco"] = num(max(huecos))
            v[f"{clave}_{arq}_ausentes"] = num(aus)
    v["tabla_fallas"] = tabla(["Falla (15 s)", "Arquitectura", "n", "Generados", "Perdidos", "% perdido",
                               "Confirmados ausentes", "Reintentos", "Peor hueco sin confirmar (s)",
                               "Notificaciones procesadas / outbox"], salida)

    def leidas(clave, arq):
        return [json.loads(p.read_text(encoding="utf-8")) for p in sorted(TR.glob(f"{clave}-r*-{arq}.json"))]

    emitidos = [100 * c["generados"] / 45000 for c in leidas("falla-ingesta", "monolito")]
    v["mono_emitido_min"], v["mono_emitido_max"] = num(min(emitidos)), num(max(emitidos))
    huecos_mono = [hueco(c) for c in leidas("falla-ingesta", "monolito")]
    v["mono_hueco_min"], v["mono_hueco_max"] = num(min(huecos_mono)), num(max(huecos_mono))
    persistencia = leidas("falla-persistencia", "distribuida")
    huecos_c4 = [hueco(c) for c in persistencia]
    v["c4_hueco_max"] = num(max(huecos_c4))
    duplicados = [c["duplicados"] for c in persistencia]
    v["c4_dup_min"], v["c4_dup_max"] = num(min(duplicados)), num(max(duplicados))
    v["c4_perdidos"] = num(sum(c["perdidos"] for c in persistencia))

    deteccion = []
    for p in sorted(TR.glob("falla-ingesta-r*-distribuida.json")):
        c = json.loads(p.read_text(encoding="utf-8"))
        inicio = next((i["epochMs"] for i in c.get("incidentes", []) if i["accion"] == "kill"), None)
        for linea in c.get("registroGateway", []):
            if "marcada como caida" in linea and inicio:
                from datetime import datetime
                sello = re.match(r"(\S+?)(\.\d+)?Z ", linea)
                if sello:
                    t = datetime.fromisoformat(sello.group(1) + (sello.group(2) or "")[:7] + "+00:00")
                    d = t.timestamp() - inicio / 1000
                    if 0 <= d < 30:
                        deteccion.append(d)
                        break
    v["deteccion_s"] = f"{num(min(deteccion), 2)} a {num(max(deteccion), 2)}" if deteccion else "—"
    v["deteccion_max"] = num(max(deteccion), 2) if deteccion else "—"

    fig, ejes = plt.subplots(3, 1, figsize=(6.4, 5.6), sharex=True, sharey=True)
    for ax, (clave, titulo) in zip(ejes, casos):
        for arq in COLOR:
            ruta = TR / f"{clave}-r1-{arq}.json"
            if not ruta.exists():
                continue
            c = json.loads(ruta.read_text(encoding="utf-8"))
            serie = dict((s, n) for s, n in c["confirmadosPorSegundo"])
            xs = list(range(0, 60))
            ax.plot(xs, [serie.get(x, 0) for x in xs], color=COLOR[arq], label=NOMBRE[arq], lw=1.4)
            if arq == "distribuida" and "inicioEpochMs" in c:
                marcas = [(i["epochMs"] - c["inicioEpochMs"]) / 1000 for i in c["incidentes"]]
                if len(marcas) == 2:
                    ax.axvspan(marcas[0], marcas[1], color="#999", alpha=0.18, label="Componente caído")
        ax.set_title(titulo, fontsize=9, loc="left")
        ax.legend(frameon=False, fontsize=7, loc="upper right")
    ejes[1].set_ylabel("Confirmados por segundo")
    ejes[-1].set_xlabel("Segundos desde el inicio de la emisión")
    guardar(fig, "fallas")


def hueco(c):
    """Mayor numero de segundos seguidos sin ninguna confirmacion durante la emision."""
    serie = dict((s, n) for s, n in c["confirmadosPorSegundo"])
    peor = actual = 0
    for s in range(0, int(c.get("segundosGenerando", 45))):
        actual = actual + 1 if serie.get(s, 0) == 0 else 0
        peor = max(peor, actual)
    return peor


# ---------------------------------------------------------------- anual
def anual(v):
    filas = leer_csv(RES / "anual" / "mediciones_anual.csv")
    a = [f for f in filas if f["etiqueta"].startswith("A-")]
    sub = defaultdict(list)
    for f in a:
        sub[(f["arquitectura"], f["workers"], f["modo"])].append(f)
    base = [float(f["segundos"]) for f in sub[("mono", "1", "local")]]
    # la primera repeticion del monolito leyo parte del subconjunto desde el disco
    base_cache = base[1:] if len(base) > 1 and base[0] > 2 * min(base) else base
    ref = statistics.median(base_cache)
    v["sub_mono_frio"] = num(base[0], 1)
    v["sub_mono"] = num(ref, 1)
    salida = [["Monolito", "1 hilo", len(base_cache), num(ref, 1), "1,00",
               num(media(f["cpu_segundos_total"] for f in sub[("mono", "1", "local")]), 1),
               num(media(f["rss_pico_mb_total"] for f in sub[("mono", "1", "local")]))]]
    curvas = {}
    for modo, texto in [("remoto", "por C4 (red)"), ("local", "disco compartido")]:
        for w in ["1", "2", "4", "8"]:
            g = sub.get(("dist", w, modo))
            if not g:
                continue
            t = statistics.median(float(f["segundos"]) for f in g)
            curvas.setdefault(modo, []).append((int(w), t))
            salida.append([f"Distribuida, {texto}", f"{w} workers", len(g), num(t, 1), num(ref / t, 2),
                           num(media(f["cpu_segundos_total"] for f in g), 1),
                           num(media(f["rss_pico_mb_total"] for f in g))])
            v[f"sub_{modo}_{w}"] = num(t, 1)
            v[f"sub_{modo}_{w}_x"] = num(ref / t, 2)
    v["tabla_subconjunto"] = tabla(["Configuración", "Paralelismo", "n", "Mediana (s)", "Aceleración",
                                    "CPU total (s)", "Memoria pico (MB)"], salida)
    fig, ax = plt.subplots(figsize=(6.4, 3.0))
    ax.axhline(ref, color=COLOR["monolito"], lw=1.6, label="Monolito (1 hilo)")
    for modo, estilo, texto in [("remoto", "-o", "Distribuida leyendo por C4"),
                                ("local", "s", "Distribuida con disco compartido")]:
        if modo in curvas:
            xs, ys = zip(*curvas[modo])
            ax.plot(xs, ys, estilo, color=COLOR["distribuida"] if modo == "remoto" else "#3b9a6f", label=texto)
    ax.set_xticks([1, 2, 4, 8])
    ax.set_xlabel("Workers analíticos")
    ax.set_ylabel("Segundos (4 GiB en caché)")
    ax.set_ylim(0)
    ax.legend(frameon=False, fontsize=8)
    guardar(fig, "anual-escalado")

    falla = [f for f in filas if f["etiqueta"].startswith("B-")]
    if falla:
        v["falla_anual_s"] = num(float(falla[-1]["segundos"]), 1)
        v["falla_anual_reasignadas"] = falla[-1]["reasignadas"]
        v["falla_anual_huella_igual"] = "sí" if falla[-1]["huella"] == a[0]["huella"] else "NO"

    completo = [f for f in filas if f["etiqueta"].startswith("C-")]
    salida = [[f["etiqueta"], "Monolito" if f["arquitectura"] == "mono" else
               f"Distribuida {f['workers']} workers, {'por C4' if f['modo'] == 'remoto' else 'disco compartido'}",
               num(f["segundos"], 1), num(756864000 / float(f["segundos"]) / 1e6, 2), num(f["cpu_segundos_total"], 1),
               num(f["rss_pico_mb_total"]), f"{num(f['carga_inicial'], 1)} → {num(f['carga_final'], 1)}",
               f"<code>{f['huella'][:10]}</code>"] for f in completo]
    v["tabla_completo"] = tabla(["Corrida", "Configuración", "Tiempo (s)", "Millones de filas/s", "CPU total (s)",
                                 "Memoria pico (MB)", "Carga del servidor (1 min)", "Huella"], salida)
    grupos = defaultdict(list)
    for f in completo:
        grupos[(f["arquitectura"], f["modo"])].append(float(f["segundos"]))
    etiquetas = [(("mono", "local"), "Monolito", COLOR["monolito"]),
                 (("dist", "remoto"), "Distribuida\n4 workers, C4", COLOR["distribuida"]),
                 (("dist", "local"), "Distribuida\n4 workers, disco", "#3b9a6f")]
    presentes = [e for e in etiquetas if e[0] in grupos]
    fig, ax = plt.subplots(figsize=(6.4, 3.0))
    for i, (k, texto, color) in enumerate(presentes):
        ax.bar(i, statistics.mean(grupos[k]), color=color)
        ax.scatter([i] * len(grupos[k]), grupos[k], color="black", zorder=3, s=16)
        ax.text(i, max(grupos[k]) + 12, f"{num(statistics.mean(grupos[k]))} s", ha="center")
    ax.axhline(900, ls="--", color="#b3261e", lw=1)
    ax.text(len(presentes) - 0.55, 915, "meta 15 min", color="#b3261e", fontsize=7, ha="right")
    ax.set_xticks(range(len(presentes)), [e[1] for e in presentes])
    ax.set_ylabel("Segundos (año completo)")
    ax.set_ylim(0, 1000)
    guardar(fig, "anual-completo")
    mono = statistics.mean(grupos[("mono", "local")])
    dist = statistics.mean(grupos[("dist", "remoto")])
    v["full_mono"] = num(mono)
    v["full_dist"] = num(dist)
    v["full_dist_local"] = num(statistics.mean(grupos[("dist", "local")])) if ("dist", "local") in grupos else "—"
    v["full_mejora_pct"] = num(100 * (mono - dist) / mono, 1)
    v["full_x"] = num(mono / dist, 2)
    v["full_max"] = num(max(max(g) for g in grupos.values()))
    v["huellas_iguales"] = "sí" if len({f["huella"] for f in completo}) == 1 else "NO"
    cpu_m = media(f["cpu_segundos_total"] for f in completo if f["arquitectura"] == "mono")
    cpu_d = media(f["cpu_segundos_total"] for f in completo if f["modo"] == "remoto")
    v["full_cpu_mono"], v["full_cpu_dist"] = num(cpu_m), num(cpu_d)
    mem_m = media(f["rss_pico_mb_total"] for f in completo if f["arquitectura"] == "mono")
    mem_d = media(f["rss_pico_mb_total"] for f in completo if f["modo"] == "remoto")
    v["full_mem_mono"], v["full_mem_dist"] = num(mem_m), num(mem_d)
    balances(v)


def balances(v):
    resumen = json.loads((ANUAL / "resumen.json").read_text(encoding="utf-8"))
    c = resumen["comparacionReferencia"]
    v["filas"] = num(resumen["filas"])
    v["invalidas"] = num(resumen["filasInvalidas"])
    v["bytes_gb"] = num(resumen["bytes"] / 1e9, 1)
    v["eventos_dataset"] = ", ".join(f"<code>{k}</code>: {num(n)}" for k, n in resumen["eventosPorCodigo"].items())
    v["clasificaciones"] = ", ".join(f"{k}: {num(n)}" for k, n in resumen["clasificaciones"].items())
    v["ref_comparadas"] = num(c["filasComparadas"])
    v["ref_coinciden"] = num(c["coincidenciaClasificacion"])
    v["ref_riesgo"] = num(c["altoRiesgoReferencia"])
    v["ref_detectado"] = num(c["altoRiesgoDetectado"])
    v["ref_fp"] = num(c["falsosPositivos"])
    v["ref_err_macro"] = num(c["maxErrorRelativoMacroPct"], 4)
    v["ref_err_med"] = num(c["maxErrorRelativoMedidoresPct"], 4)
    v["ref_dif_pct"] = num(c["maxDiferenciaPorcentajePerdidasPuntos"], 2)

    t = leer_csv(ANUAL / "balance_transformadores.csv")
    criticos = sorted(resumen["transformadoresCriticos"])
    por_t = defaultdict(dict)
    for f in t:
        por_t[f["transformer_id"]][int(f["mes"][5:])] = f
    normales = [float(f["porcentaje_perdidas"]) for f in t if f["clasificacion"] == "NORMAL"]
    v["normal_min"], v["normal_max"] = num(min(normales), 2), num(max(normales), 2)
    eventos = {}
    ruta_eventos = RAIZ / "datos" / "eventos_cuadrillas.csv"
    if ruta_eventos.exists():
        for e in leer_csv(ruta_eventos):
            eventos.setdefault(e["transformer_id"], []).append(f"{e['fecha_hora'][:10]} {e['tipo_evento']}")
    salida = []
    for tr in criticos:
        meses = por_t[tr]
        altos = [m for m in sorted(meses) if meses[m]["clasificacion"] in ("WATCH", "CRITICAL")]
        perdida = sum(float(meses[m]["perdida_kwh"]) for m in altos)
        salida.append([tr, meses[1]["circuit_id"], f"{MESES[altos[0] - 1]}–{MESES[altos[-1] - 1]} ({len(altos)})",
                       num(media(meses[m]["porcentaje_perdidas"] for m in altos), 2), num(perdida),
                       "<br>".join(eventos.get(tr, ["—"]))])
    v["tabla_criticos"] = tabla(["Transformador", "Circuito", "Meses en alerta", "% medio en alerta",
                                 "kWh perdidos en alerta", "Reporte de cuadrilla en el dataset"], salida)
    v["criticos"] = ", ".join(criticos)
    v["n_criticos"] = num(len(criticos))

    circuitos = leer_csv(ANUAL / "balance_circuitos.csv")
    por_c = defaultdict(dict)
    for f in circuitos:
        por_c[f["circuit_id"]][int(f["mes"][5:])] = f
    salida = [[cid] + [num(meses[m]["porcentaje_perdidas"], 2) for m in range(1, 13)]
              for cid, meses in sorted(por_c.items())]
    v["tabla_circuitos"] = tabla(["Circuito (% pérdidas)"] + MESES, salida, "datos compacta")
    macro = sum(float(f["energia_macromedidores_kwh"]) for f in circuitos)
    perdida = sum(float(f["perdida_kwh"]) for f in circuitos)
    v["energia_anual"] = num(macro)
    v["perdida_anual"] = num(perdida)
    v["perdida_anual_pct"] = num(100 * perdida / macro, 2)
    v["circuito_max"] = num(max(float(f["porcentaje_perdidas"]) for f in circuitos), 2)
    v["circuitos_criticos"] = ", ".join(resumen["circuitosCriticos"]) or "ninguno"

    fig, ax = plt.subplots(figsize=(6.4, 3.2))
    paleta = ["#1d5fa7", "#c4571c", "#3b9a6f", "#7b3fb5", "#8a6d1d", "#b3261e"]
    for color, tr in zip(paleta, criticos):
        ax.plot(range(1, 13), [float(por_t[tr][m]["porcentaje_perdidas"]) for m in range(1, 13)], marker="o",
                color=color, label=tr, ms=4)
    ax.axhline(10, ls="--", color="#555", lw=1, label="Umbral 10 %")
    ax.set_xticks(range(1, 13), MESES)
    ax.set_ylabel("% de pérdidas")
    ax.set_ylim(0)
    ax.legend(frameon=False, ncol=3, fontsize=7)
    guardar(fig, "balance-criticos")


def api(v):
    r = json.loads((RES / "api-externa.json").read_text(encoding="utf-8"))
    nombres = {"indicadores": "Indicadores de calidad y continuidad", "historialConsumo": "Historial de consumo",
               "balanceMensual": "Balance mensual (C9)"}
    v["tabla_api"] = tabla(["Recurso", "Peticiones", "Exitosas", "p50 ms", "p95 ms", "p99 ms", "Máx ms"],
                           [[nombres[k], num(x["muestras"]), num(x["exitosas"]), num(x["p50Ms"], 1),
                             num(x["p95Ms"], 1), num(x["p99Ms"], 1), num(x["maxMs"], 1)]
                            for k, x in r["recursos"].items()])
    v["tabla_acceso"] = tabla(["Caso", "Esperado", "Obtenido"],
                              [[c["caso"], c["esperado"], c["obtenido"]] for c in r["controlDeAcceso"]])
    v["api_p95_max"] = num(max(r["recursos"][k]["p95Ms"] for k in ("indicadores", "historialConsumo")), 0)
    v["api_balance_p95"] = num(r["recursos"]["balanceMensual"]["p95Ms"], 0)
    v["acceso_ok"] = f"{sum(c['esperado'] == c['obtenido'] for c in r['controlDeAcceso'])} de {len(r['controlDeAcceso'])}"


def imprimir(html):
    candidatos = [shutil.which("chrome"), r"C:\Program Files\Google\Chrome\Application\chrome.exe",
                  r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe", shutil.which("chromium")]
    navegador = next((c for c in candidatos if c and Path(c).exists()), None)
    if not navegador:
        sys.exit("No encontre Chrome ni Edge para imprimir el PDF")
    subprocess.run([navegador, "--headless=new", "--disable-gpu", "--no-pdf-header-footer",
                    "--virtual-time-budget=10000", f"--print-to-pdf={PDF}", html.as_uri()],
                   check=True, capture_output=True, timeout=180)


def main():
    valores = {}
    tiempo_real(valores)
    anual(valores)
    api(valores)
    partes = [p.read_text(encoding="utf-8") for p in sorted((INFORME / "secciones").glob("*.html"))]
    cuerpo = "\n".join(partes)
    faltan = sorted({m for m in re.findall(r"\{\{([\w-]+)\}\}", cuerpo) if m not in valores})
    if faltan:
        sys.exit("Faltan valores para: " + ", ".join(faltan))
    cuerpo = re.sub(r"\{\{([\w-]+)\}\}", lambda m: str(valores[m.group(1)]), cuerpo)
    estilos = (INFORME / "estilos.css").read_text(encoding="utf-8")
    html = INFORME / "informe.html"
    html.write_text("<!doctype html><html lang='es'><head><meta charset='utf-8'><title>Informe de Arquitectura "
                    f"Smart Grid AMI</title><style>{estilos}</style></head><body>{cuerpo}</body></html>",
                    encoding="utf-8")
    # las secciones usan rutas relativas a docs/informe/secciones
    texto = html.read_text(encoding="utf-8").replace('src="../diagramas/', 'src="../diagramas/')
    html.write_text(texto, encoding="utf-8")
    imprimir(html.resolve())
    (INFORME / "valores.json").write_text(json.dumps({k: v for k, v in valores.items() if not k.startswith("tabla")},
                                                     indent=1, ensure_ascii=False), encoding="utf-8")
    print("Informe generado en", PDF)


if __name__ == "__main__":
    main()
