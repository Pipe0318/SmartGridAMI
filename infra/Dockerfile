# Una sola imagen con los tres jar. Se compila antes con scripts/compilar.ps1 (o mvn package).
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY src/arquitectura-distribuida/target/arquitectura-distribuida-1.0.0.jar distribuida.jar
COPY src/monolito-base/target/monolito-base-1.0.0.jar monolito.jar
COPY src/simulador-ami/target/simulador-ami-1.0.0.jar simulador.jar
RUN mkdir -p /resultados && chown 10001:10001 /resultados
USER 10001:10001
ENTRYPOINT ["java", "-jar"]
CMD ["distribuida.jar"]
