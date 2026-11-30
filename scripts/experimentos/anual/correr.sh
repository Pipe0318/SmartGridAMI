#!/usr/bin/env bash
# Una corrida del analisis anual (monolito o distribuida) y su medicion.
#   correr.sh <etiqueta> <mono|dist> <workers> <remoto|local> <hasta_bytes|0> [matar_worker_a_los_s]
# Variables: BASE (carpeta de trabajo), DATOS (carpeta del dataset, solo lectura), JAVA
set -u
ETIQUETA=$1; ARQ=$2; WORKERS=$3; MODO=$4; HASTA=$5; MATAR=${6:-0}
BASE=${BASE:-$HOME/ami_entrega_final}
DATOS=${DATOS:-$HOME/ingesoft_iv_proyecto_final_datos/dataset_anual_completo}
JAVA=${JAVA:-$(ls -d "$BASE"/jre/*/bin/java 2>/dev/null | head -1)}
JAVA=${JAVA:-java}
HIST="$DATOS/telemetria_ami_piloto.csv"
OUT="$BASE/resultados/anual/$ETIQUETA"
CSV="$BASE/resultados/mediciones_anual.csv"
rm -rf "$OUT"; mkdir -p "$OUT"
[ -f "$CSV" ] || echo "etiqueta,arquitectura,workers,modo,bytes,segundos,cpu_segundos_total,rss_pico_mb_total,carga_inicial,carga_final,filas,reasignadas,huella" > "$CSV"
PUERTO_C4=${PUERTO_C4:-23020}; PUERTO_C8=${PUERTO_C8:-23030}
CARGA0=$(cut -d' ' -f1 /proc/loadavg)
medido() { /usr/bin/time -f "%U %S %M" -o "$1" nice -n 5 "${@:2}"; }

if [ "$ARQ" = mono ]; then
  medido "$OUT/t-monolito.txt" "$JAVA" -Xmx1g -jar "$BASE/lib/monolito-base-1.0.0.jar" anual \
      --datos "$DATOS" --telemetria "$HIST" --salida "$OUT" --hasta-bytes "$HASTA" > "$OUT/monolito.log" 2>&1
else
  JAR="$BASE/lib/arquitectura-distribuida-1.0.0.jar"
  export AMI_HISTORICO="$HIST" AMI_DATOS="$DATOS"
  export AMI_HISTORICO_ENDPOINTS="tcp -h 127.0.0.1 -p $PUERTO_C4"
  export AMI_ANALITICA_ENDPOINTS="tcp -h 127.0.0.1 -p $PUERTO_C8"
  export AMI_PROXY_HISTORICO="IConsultaHistorica:tcp -h 127.0.0.1 -p $PUERTO_C4"
  export AMI_PROXY_COORDINADOR="CoordinadorAnalitico:tcp -h 127.0.0.1 -p $PUERTO_C8"
  [ "$MATAR" != 0 ] && export AMI_PLAZO_PARTICION_S=${AMI_PLAZO_PARTICION_S:-30}
  medido "$OUT/t-c4.txt" "$JAVA" -Xmx512m -jar "$JAR" historico > "$OUT/c4.log" 2>&1 &
  P_C4=$!
  PIDS=()
  for i in $(seq 1 "$WORKERS"); do
    if [ "$MODO" = local ]; then L="$HIST"; else L=""; fi
    AMI_HISTORICO_LOCAL="$L" medido "$OUT/t-w$i.txt" "$JAVA" -Xmx384m -jar "$JAR" worker-analitico --una-vez --nombre "w$i" > "$OUT/w$i.log" 2>&1 &
    PIDS+=($!)
  done
  if [ "$MATAR" != 0 ]; then
    # inyeccion de falla: se mata el worker 1 mientras procesa
    ( sleep "$MATAR"; pkill -KILL -f "^[^ ]*java .*$JAR worker-analitico --una-vez --nombre w1\$" && echo "worker w1 eliminado a los ${MATAR}s" > "$OUT/falla.txt" ) &
  fi
  medido "$OUT/t-c8.txt" "$JAVA" -Xmx1g -jar "$JAR" analitica --una-vez --salida "$OUT" --hasta-bytes "$HASTA" > "$OUT/c8.log" 2>&1
  for p in "${PIDS[@]}"; do wait "$p" 2>/dev/null; done
  # C4 es un servicio: se le pide terminar para que quede su medicion
  pkill -TERM -f "^[^ ]*java .*$JAR historico\$" ; wait "$P_C4" 2>/dev/null
fi
CARGA1=$(cut -d' ' -f1 /proc/loadavg)
python3 - "$OUT" "$CSV" "$ETIQUETA" "$ARQ" "$WORKERS" "$MODO" "$CARGA0" "$CARGA1" <<'PY'
import glob, json, sys
out, csv, etiqueta, arq, workers, modo, c0, c1 = sys.argv[1:9]
cpu = rss = 0.0
for f in glob.glob(out + "/t-*.txt"):
    lineas = [l.split() for l in open(f) if len(l.split()) == 3]
    if lineas:
        u, s, m = lineas[-1]
        cpu += float(u) + float(s)
        rss += float(m) / 1024
try:
    r = json.load(open(out + "/resumen.json"))
    e = r["ejecucion"]
    fila = [etiqueta, arq, workers, modo, r["bytes"], e["segundos"], round(cpu, 1), round(rss), c0, c1,
            r["filas"], e.get("reasignadas", 0), r["huellaResultado"]]
except Exception as ex:
    fila = [etiqueta, arq, workers, modo, 0, "FALLO", round(cpu, 1), round(rss), c0, c1, 0, 0, type(ex).__name__]
with open(csv, "a") as salida:
    salida.write(",".join(map(str, fila)) + "\n")
print(",".join(map(str, fila)))
PY
