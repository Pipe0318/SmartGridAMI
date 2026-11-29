# Simulador AMI

Módulo Java de Persona 2. En T00 contiene únicamente el esqueleto de compilación y una prueba de generación Slice aislada. No define el contrato R12 ni incluye lógica de simulación.

## Requisitos fijados para T00

- JDK 21 (compilación con `--release 21`)
- Apache Maven 3.9.16
- ZeroC Ice 3.7.11: dependencia Java `com.zeroc:ice:3.7.11` y `slice2java` 3.7.11 disponible en `PATH`
- JUnit Jupiter 5.12.2 para pruebas

La versión de `slice2java` debe corresponder a la dependencia Ice. Para otra ubicación del compilador se puede pasar `-Dslice2java.executable="ruta\a\slice2java.exe"` a Maven.

## Compilar y ejecutar el smoke test

Desde la raíz del repositorio:

```powershell
mvn -f src/simulador-ami/pom.xml clean verify
```

El build genera código desde `src/test/slice/BootstrapSmoke.ice` dentro de `target/` y verifica que compile con el runtime Ice. Este Slice existe solo para comprobar el toolchain; no es un contrato compartido ni R12. No requiere ni usa un build raíz.

La configuración y los secretos del Ice runtime deben suministrarse fuera del repositorio. Los escenarios, el emisor Ice y los receptores productivos se implementan o acuerdan en tareas posteriores con sus propietarios.
