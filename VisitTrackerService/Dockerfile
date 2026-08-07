# ---- build stage ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY service/pom.xml service/
COPY integration-tests/pom.xml integration-tests/
RUN mvn -q -pl service dependency:go-offline || true
COPY service/src service/src
RUN mvn -q -pl service -am package -DskipTests

# ---- runtime stage ----
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/service/target/*-exec.jar app.jar
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
