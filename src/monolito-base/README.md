# Monolito base — Persona 3

Línea base en un solo proceso Java 21, llamadas síncronas C1/C2 → C3/C4 y almacenamiento JDBC local. Sin Broker, workers distribuidos ni colas. Etapas 1–4 implementadas localmente. No incluye aún receptor Ice, API de dashboard, seguridad ni analítica anual R7.

## Ejecutar y probar

En `src/monolito-base`, con Java 21 y Maven:

```powershell
mvn clean verify
mvn exec:java "-Dexec.mainClass=edu.icesi.smartgrid.ami.monolith.Main" "-Dexec.args=--demo"
```

El POM propone HSQLDB 2.7.4 (dependencia de runtime) para desarrollo local. No es una selección de almacenamiento definitiva para los experimentos. El catálogo `src/main/resources/events-demo.properties` es de demostración. El proceso `--demo` usa `AMI_DATA_DIR` o `data/` y genera únicamente un pequeño dataset local ficticio. No lo mezcles con el dataset docente. Los archivos de la base y compilación están ignorados por Git.

Verificación alternativa sin Maven: `python verify.py --jdbc-jar "ruta/al/hsqldb.jar"`. Este script usa `javac`, ejecuta todas las pruebas y crea un JAR en `target/local/`. Para una ejecución con JDBC fuera de Maven, en Windows: `java -cp "target/local/monolito-base.jar;C:/ruta/hsqldb.jar" edu.icesi.smartgrid.ami.monolith.Main --demo`.

## Alcance y decisiones provisionales

- R12: siete campos exactos, timestamp local estricto sin zona implícita; metadatos separados siguiendo propuesta P2 v0.1. No se valida unidad ni se aplica umbral eléctrico; los códigos son configurables.
- R1: clasificación por catálogo candidato; un código desconocido se registra sin prioridad inventada. No se modela aún el ciclo de vida completo de alarmas ni se equipara tamper con fraude confirmado. Los reportes de campo no generan lecturas eléctricas. La relación real de fusibles y acometidas con transformadores está pendiente.
- R6: registro, lectura/evento, y actualización del último estado se confirman en una transacción. El acuse local se devuelve después del commit. Un identificador repetido con contenido idéntico no duplica registros; contenido diferente produce conflicto. La semántica Ice será acordada en etapa 6. No se garantiza exactly-once de transporte.
- R4/R9: estados por medidor y agregación provisional por transformador/circuito. Lecturas atrasadas no revierten el estado. Un elemento sin datos se representa como UNKNOWN; el orden de severidad es una política demo y una nueva lectura normal no cierra automáticamente el ciclo de vida de la alarma. Reportes de campo quedan visibles como eventos, sin alterar artificialmente estados de telemetría.
- C6: registro local de jerarquía zona/circuito/transformador/medidor para verificar persistencia. No es importador del dataset docente ni contiene inventario real. El esquema local, índices, volumen y selección de DB deben acordarse para comparabilidad con P4.
- C8/C9: no se duplican fórmulas; se integrará la biblioteca de P2 en etapa 8.
