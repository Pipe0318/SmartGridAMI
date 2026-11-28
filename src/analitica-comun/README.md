# Analítica común R7

Biblioteca Java local de Persona 2. El núcleo R7 será independiente de Ice, red, base de datos, I/O y orquestación. En T00 solo se configura el build y un smoke test; no se implementan reglas ni algoritmos analíticos.

## Requisitos fijados para T00

- JDK 21 (compilación con `--release 21`)
- Apache Maven 3.9.16
- JUnit Jupiter 5.12.2 para pruebas

El `pom.xml` no declara dependencias de Ice. Las arquitecturas consumidoras podrán incorporar este artefacto cuando sus responsables definan el contrato de integración.

## Compilar y ejecutar el smoke test

Desde la raíz del repositorio:

```powershell
mvn -f src/analitica-comun/pom.xml clean verify
```

Este módulo es independiente y no requiere un POM agregador ni cambios al build raíz.
