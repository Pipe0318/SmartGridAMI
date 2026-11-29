# T00 — Inicialización exclusiva de Persona 2

**Primera tarea obligatoria.** Estado: completada el 2026-11-28; ejecución registrada al final de este documento. F4/F5: proyecto desde cero, pero el alcance de creación se limita estrictamente a los módulos propios. Este documento prevalece sobre cualquier instrucción previa de creación global.

## 1. Frontera de escritura

Solo crear/modificar `src/simulador-ami/`, `src/analitica-comun/`, `scripts/datos/` y `docs/specs/persona-2/`. Se permite crear los directorios ancestros indispensables para esas rutas si no existen. No crear ni modificar el POM/build, README, .gitignore, CI, configuración Git, infraestructura, contratos comunes ni otros archivos de raíz. No crear siquiera placeholders de monolito, distribuido, dashboard, broker, model o diagramas. Leer archivos externos existentes únicamente para compatibilidad. Si se necesita un cambio común, registrar propuesta para el responsable; no ejecutarlo.

## 2. Árbol propio objetivo

Propuesta Maven independiente por módulo (si no hay estándar del equipo); nombres de paquetes y versiones se confirman durante T00. Los scripts de datos se preparan sin imponer formato docente ni motor de almacenamiento.

```text
src/
├── simulador-ami/
│   ├── README.md
│   ├── .gitignore
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/       # config, domain, topology, devices, generator,
│       │   │               # events, concurrency, transport/ice, metrics
│       │   └── resources/
│       └── test/
│           ├── java/
│           ├── resources/
│           └── slice/      # smoke test aislado, si procede
└── analitica-comun/
    ├── README.md
    ├── .gitignore
    ├── pom.xml            # biblioteca Java JAR independiente
    └── src/
        ├── main/java/     # domain, normalization, balance, classification, validation
        └── test/
            ├── java/
            └── resources/
scripts/
└── datos/
    ├── README.md
    ├── .gitignore
    ├── fixtures/          # solo datos sintéticos pequeños
    └── mappings/          # sin inventar columnas docentes
```

Las specs ya entregadas permanecen en `docs/specs/persona-2/`. No se requiere un agregador raíz ni POM padre inexistente. Si Maven no es la herramienta acordada, mantener la separación con su equivalente. Versionar carpetas necesarias mediante marcadores cuando estén vacías, sin crear clases de negocio ficticias. Las dependencias futuras se declaran dentro del módulo propio. Los consumidores incorporarán R7 como dependencia cuando sus responsables lo decidan.

## 3. Ejecución de T00

1. Identificar la raíz de trabajo y comprobar si existe Git o configuración de equipo en modo lectura. Registrar el estado previo de archivos propios y ajenos; no inicializar Git ni crear remotos. No crear repositorios anidados.
2. Comprobar `java -version`, `javac -version`, herramienta de build, compatibilidad JDK/Ice/generador Slice y JUnit mediante documentación oficial correspondiente a las versiones instaladas. Fijar versiones en manifests propios y registrar decisiones en las specs. Maven es propuesta, no requisito docente. Si hay estándar de equipo, respetarlo; si falta, dejar explícita la propuesta reversible.
3. Crear físicamente las tres rutas y manifests locales. El simulador declara Ice y pruebas; R7 es JAR sin Ice, red, DB u orquestación. No depender de manifests raíz no disponibles. No añadir dependencias de infraestructura sin contrato. Usar paquetes base consistentes (propuesta `edu.icesi.smartgrid.ami`).
4. Preparar generación Slice en el simulador con un smoke aislado si hace falta, sin inventar operaciones R12 ni contratos públicos. No crear `contracts/` en la raíz; importar el Slice común aprobado cuando exista. Excluir fuentes generadas y artefactos de build en los ignores locales.
5. Crear smoke tests mínimos propios y documentación de comandos locales, exclusión de secretos/dataset y límites de responsabilidad. Solo clases inocuas si son necesarias para probar compilación. Preparar scripts/datos con README, fixtures y mappings vacíos de datos reales; no implementar parsers aún.
6. Ejecutar build y pruebas desde la raíz existente usando, si Maven, `mvn -f src/simulador-ami/pom.xml clean verify` y `mvn -f src/analitica-comun/pom.xml clean verify`. Verificar dependencias, herramienta Slice y generación aislada si procede. Registrar salida real y versiones. Revisar diff y archivos nuevos contra estado inicial (incluidos no rastreados); si no existe Git, comparar inventarios. No tocar archivos fuera del alcance para hacer pasar el build.
7. Verificar AT-26–28 y registrar evidencia. Sugerir commit `chore(persona-2): bootstrap AMI simulator and shared analytics modules` con staging explícito de rutas propias, sin añadir archivos de compañeros. No hacer commit/push sin autorización. Terminar T00 sin avanzar a T01 ni a la lógica funcional.

## 4. Definition of Done

- Las tres rutas propias existen y son versionables; ningún archivo ajeno nuevo, editado o eliminado por T00, ni siquiera placeholders.
- Los dos módulos Java propios compilan y sus smoke tests pasan; versiones compatibles y comandos locales documentados.
- Simulador preparado para Ice, R7 independiente de Ice y orquestación; sin contrato R12 definitivo inventado.
- Documentación local, ignores, fixtures sintéticos, evidencia de cambios y decisiones verificadas.
- Si faltan herramientas o un acuerdo indispensable, reportar T00 parcial/bloqueada con evidencia; no declarar compilación exitosa ni avanzar antes del gate.

## 5. Fuera de alcance

Estructura global, build/README/CI raíz, monolito, arquitectura distribuida, broker, workers, dashboard, infraestructura, diagrama de despliegue y cualquier implementación ajena. Tampoco implementar aún balances, eventos, simulación concurrente, carga histórica ni pruebas experimentales. En fases posteriores solo se colaborará mediante contratos, pruebas del lado propio y evidencia; los responsables de cada arquitectura implementan y ejecutan sus consumidores.

## Control adicional F6
Antes de crear archivos, leer 14 y registrar rutas prohibidas de P1/P3/P4. La validación final de T00 incluye archivos nuevos no rastreados y diferencias previas del equipo; nunca borrar ni revertir trabajo ajeno. No crear `tests/performance/`, `infra/`, `dashboard/`, `model/` ni docs de arquitectura/diagramas; no modificar sus archivos aunque falten. La única excepción documental es la carpeta de specs propias; no crear documentación global.

## Registro de ejecución T00 — 2026-11-28

**Estado:** completada. Se conservó la rama existente `main`; no se inicializó Git, no se creó otra rama y no se hizo commit.

**Toolchain comprobada:** Eclipse Temurin OpenJDK/Javac 21.0.4; Apache Maven 3.9.16; ZeroC Ice Java runtime `com.zeroc:ice:3.7.11`; `slice2java` 3.7.11. Ambos builds fijan Java release 21, JUnit Jupiter 5.12.2, Maven Compiler Plugin 3.14.1 y Surefire 3.5.5. El simulador fija además Exec Maven Plugin 3.5.0, Build Helper 3.6.1 y Antrun 3.1.0 para generar y compilar un Slice de prueba aislado. La versión del runtime coincide con el compilador instalado.

**Verificación ejecutada:**

- `mvn -f src/simulador-ami/pom.xml clean verify` — `BUILD SUCCESS`; genera y compila el Slice de smoke y ejecuta 1 prueba (0 fallos).
- `mvn -o -f src/simulador-ami/pom.xml clean verify` — repetición sin red: `BUILD SUCCESS`; 1 prueba (0 fallos).
- `mvn -o -f src/analitica-comun/pom.xml clean verify` — `BUILD SUCCESS`; 1 prueba (0 fallos). Repetido una segunda vez con el mismo resultado.
- El POM de `analitica-comun` declara únicamente JUnit en alcance de pruebas y no declara ni resuelve Ice.

**Alcance e inventario:** al inicio solo existía el README raíz y las especificaciones preexistentes sin seguimiento en `docs/specs/persona-2/`; `src/` y `scripts/` no existían. Los archivos técnicos nuevos están exclusivamente en `src/simulador-ami/`, `src/analitica-comun/` y `scripts/datos/`; también se actualizaron `00-README.md`, `08-tasks.md`, `10-pendientes-trazabilidad.md` y este documento para registrar el cierre de T00. Los artefactos Maven quedan en `target/` e ignorados localmente. La revisión final de `git status --short --untracked-files=all` no muestra altas, ediciones ni eliminaciones fuera de las rutas técnicas y documentales propias permitidas; los archivos de P1/P3/P4 y la raíz permanecen intactos.

**Criterios T00:** AT-26 y AT-27 verificados. AT-28 se cubrió repitiendo los builds limpios; no se hizo checkout limpio porque el repositorio no tiene un commit inicial de este esqueleto y ya contiene las especificaciones propias sin seguimiento. Las instrucciones reproducibles quedan en los README de cada módulo. El Slice smoke es únicamente de prueba: no define operaciones R12. No se implementaron algoritmos, simulación, parsers, carga histórica, consumidores ni pruebas comparativas.
