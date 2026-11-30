"""Escenario de interoperabilidad: latencia de la API externa con clientes concurrentes y control de acceso.

Con la distribuida arriba y los resultados anuales cargados:
    python scripts/experimentos/api_externa.py
Verifica el HTTPS con el certificado raiz de Caddy (no desactiva la validacion).
"""
import json
import os
import socket
import ssl
import subprocess
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[2]
SALIDA = RAIZ / "docs" / "resultados" / "api-externa.json"
BASE = "https://localhost:8443"


_resolver = socket.getaddrinfo


def solo_ipv4(host, port, family=0, *resto):
    # los puertos se publican solo en IPv4; sin esto Windows prueba ::1 y pierde 2 s en cada conexion
    return _resolver(host, port, socket.AF_INET, *resto)


socket.getaddrinfo = solo_ipv4


def clave_demo():
    for linea in (RAIZ / "infra" / ".env").read_text(encoding="utf-8-sig").splitlines():
        if linea.startswith("AMI_CLAVE_DEMO="):
            return linea.split("=", 1)[1].strip()
    raise SystemExit("Falta AMI_CLAVE_DEMO en infra/.env")


def contexto_tls():
    carpeta = tempfile.mkdtemp()
    destino = Path(carpeta) / "root.crt"
    entorno = dict(os.environ, MSYS_NO_PATHCONV="1")
    subprocess.run(["docker", "compose", "-f", "infra/compose.yaml", "cp", "https:/ca/root.crt", str(destino)],
                   cwd=RAIZ, check=True, capture_output=True, env=entorno)
    contexto = ssl.create_default_context(cafile=str(destino))
    return contexto


def pedir(contexto, ruta, token=None, cuerpo=None):
    datos = json.dumps(cuerpo).encode() if cuerpo is not None else None
    peticion = urllib.request.Request(BASE + ruta, data=datos)
    if token:
        peticion.add_header("Authorization", "Bearer " + token)
    inicio = time.perf_counter()
    try:
        with urllib.request.urlopen(peticion, context=contexto, timeout=30) as r:
            return r.status, r.read(), (time.perf_counter() - inicio) * 1000
    except urllib.error.HTTPError as e:
        return e.code, e.read(), (time.perf_counter() - inicio) * 1000


def percentiles(tiempos):
    t = sorted(tiempos)
    p = lambda q: round(t[max(0, min(len(t) - 1, int(len(t) * q / 100 + 0.999999) - 1))], 1)
    return {"muestras": len(t), "p50Ms": p(50), "p95Ms": p(95), "p99Ms": p(99), "maxMs": round(t[-1], 1)}


def main():
    contexto, clave = contexto_tls(), clave_demo()

    def token(usuario):
        estado, cuerpo, _ = pedir(contexto, "/api/auth/login", cuerpo={"usuario": usuario, "clave": clave})
        if estado != 200:
            raise SystemExit(f"login {usuario}: {estado} {cuerpo[:200]}")
        return json.loads(cuerpo)["token"]

    creg, ciudadano, operador, analista = token("creg"), token("ciudadano"), token("op01"), token("analista")
    resultado = {"fecha": time.strftime("%Y-%m-%dT%H:%M:%S"), "concurrencia": 20, "recursos": {}}
    casos = {
        "indicadores": [f"/api/externa/v1/indicadores?mes=2025-{m:02d}" for m in range(1, 13)],
        "historialConsumo": [f"/api/externa/v1/consumo/SM-{n:04d}" for n in range(1, 101)],
    }
    for nombre, rutas in casos.items():
        pedidos = [rutas[i % len(rutas)] for i in range(600)]
        with ThreadPoolExecutor(20) as hilos:
            respuestas = list(hilos.map(lambda r: pedir(contexto, r, creg), pedidos))
        ejemplo = json.loads(respuestas[0][1])
        resultado["recursos"][nombre] = {
            **percentiles([r[2] for r in respuestas]),
            "exitosas": sum(r[0] == 200 for r in respuestas),
            "elementosEnElPrimero": len(ejemplo.get("indicadores", ejemplo.get("consumoMensual", []))),
        }
    # consultas de balance de C9, la meta que viene del parcial (95 % en menos de 30 s)
    with ThreadPoolExecutor(20) as hilos:
        respuestas = list(hilos.map(
            lambda i: pedir(contexto, f"/api/analitica/balances?mes=2025-{i % 12 + 1:02d}", analista), range(240)))
    resultado["recursos"]["balanceMensual"] = {**percentiles([r[2] for r in respuestas]),
                                               "exitosas": sum(r[0] == 200 for r in respuestas)}
    negativos = [
        ("sin token", "/api/externa/v1/indicadores", None, 401),
        ("token alterado", "/api/externa/v1/indicadores", creg[:-3] + "abc", 401),
        ("operador consultando consumo", "/api/externa/v1/consumo/SM-0001", operador, 403),
        ("ciudadano consultando medidor ajeno", "/api/externa/v1/consumo/SM-0002", ciudadano, 403),
        ("ciudadano consultando su medidor", "/api/externa/v1/consumo/SM-0001", ciudadano, 200),
    ]
    resultado["controlDeAcceso"] = [
        {"caso": caso, "esperado": esperado, "obtenido": pedir(contexto, ruta, t)[0]}
        for caso, ruta, t, esperado in negativos]
    SALIDA.parent.mkdir(parents=True, exist_ok=True)
    SALIDA.write_text(json.dumps(resultado, indent=1, ensure_ascii=False), encoding="utf-8")
    print(json.dumps(resultado, indent=1, ensure_ascii=False))


if __name__ == "__main__":
    main()
