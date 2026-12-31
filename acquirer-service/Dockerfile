# Image du service acquirer-service (port 8082).
# Contexte de construction = la RACINE du dépôt (le pom parent s'y trouve) :
#   docker build -f acquirer-service/Dockerfile -t acquirer-service .
# (docker compose le fait pour vous : docker compose up -d --build)
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
# Le pom parent d'abord, puis le code de CE service seulement : les autres services ne sont pas copiés,
# et une modification ailleurs n'invalide pas cette image.
COPY pom.xml ./pom.xml
COPY acquirer-service/pom.xml acquirer-service/pom.xml
COPY acquirer-service/src acquirer-service/src
# Le cache Maven évite de retélécharger les dépendances à chaque construction.
RUN --mount=type=cache,target=/root/.m2 \
    mvn -q -B -f acquirer-service/pom.xml package -DskipTests \
    && cp acquirer-service/target/*.jar /app.jar

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 app
WORKDIR /app
COPY --from=build /app.jar app.jar
USER app
EXPOSE 8082
# La JVM respecte la limite mémoire du conteneur.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
