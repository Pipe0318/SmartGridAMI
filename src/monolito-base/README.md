# Monolito base — Persona 3

Línea base en un único proceso Java 21; sin broker, colas ni workers distribuidos. Etapa 1: arranque y configuración local, todavía sin receptor de red.

## Verificación

Desde `src/monolito-base`: `mvn clean verify` (Maven instalado y repositorios accesibles), o `python verify.py` (JDK 21 en PATH). La segunda ruta compila fuentes y pruebas, ejecuta la suite y crea un JAR. `java -jar target/local/monolito-base.jar --check` verifica el arranque. No modificar los módulos de otras personas.
