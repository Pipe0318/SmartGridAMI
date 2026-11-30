# Informe

`generar.py` lee `docs/resultados/`, calcula las tablas, dibuja las gráficas en `docs/resultados/graficas/`, junta las secciones de `docs/informe/secciones/` y las imprime a PDF con Chrome o Edge.

```powershell
python -m pip install matplotlib
```

```powershell
python scripts/informe/generar.py
```

Las cifras del texto son marcadores `{{nombre}}`: salen de los datos, así que si se repiten los experimentos el informe se actualiza solo. Las conclusiones escritas sí hay que revisarlas.
