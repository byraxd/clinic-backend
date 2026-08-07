# Build stage: compile the service module (unit/IT tests run in CI, not here)
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY service/pom.xml service/pom.xml
COPY integration-tests/pom.xml integration-tests/pom.xml
COPY service/src service/src
RUN mvn -q -pl service -am -DskipTests package

# Run stage: only the exec (repackaged boot) jar
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/service/target/*-exec.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
