#!/usr/bin/env bash
# Protocolo completo del experimento anual. Se corre en el servidor donde esta el dataset.
#   nohup bash plan.sh > plan.log 2>&1 &
cd "$(dirname "$0")" || exit 1
BASE=${BASE:-$HOME/ami_entrega_final}
DATOS=${DATOS:-$HOME/ingesoft_iv_proyecto_final_datos/dataset_anual_completo}
SUB=${SUB:-4294967296}          # subconjunto de 4 GiB para repetir muchas veces con el archivo en cache
echo "inicio $(date)"; nproc; free -h; cat /proc/loadavg

# Fase A: subconjunto en cache de paginas. Mide el efecto del paralelismo cuando el disco no es el limite.
head -c "$SUB" "$DATOS/telemetria_ami_piloto.csv" > /dev/null
for rep in 1 2 3; do
  bash correr.sh "A-mono-r$rep" mono 1 local "$SUB"
  for w in 1 2 4 8; do bash correr.sh "A-dist-w$w-remoto-r$rep" dist "$w" remoto "$SUB"; done
  bash correr.sh "A-dist-w4-local-r$rep" dist 4 local "$SUB"
done

# Fase B: tolerancia a fallas en la analitica (se mata un worker a mitad de camino)
bash correr.sh "B-dist-w4-falla" dist 4 remoto "$SUB" 8

# Fase C: anio completo (47 GB, lectura desde disco)
bash correr.sh "C-mono-r1" mono 1 local 0
bash correr.sh "C-dist-w4-remoto-r1" dist 4 remoto 0
bash correr.sh "C-dist-w4-local-r1" dist 4 local 0
bash correr.sh "C-mono-r2" mono 1 local 0
bash correr.sh "C-dist-w4-remoto-r2" dist 4 remoto 0
echo "fin $(date)"
echo TERMINADO > "$BASE/resultados/anual.terminado"
