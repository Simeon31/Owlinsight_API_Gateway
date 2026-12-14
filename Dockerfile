FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /workspace
COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre

WORKDIR /app
COPY --from=build /workspace/target/*.jar app.jar
RUN useradd --system --create-home appuser \
    && chown appuser:appuser app.jar

USER appuser

EXPOSE 9000
ENTRYPOINT ["java", "-jar", "app.jar"]
