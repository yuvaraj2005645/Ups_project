# Multi-stage Dockerfile required by Render (Render has no native Java/Maven runtime).
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app

COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B clean package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S fleetops && adduser -S fleetops -G fleetops
COPY --from=build /app/target/fleetops-backend-0.0.1-SNAPSHOT.jar app.jar
RUN chown fleetops:fleetops app.jar

USER fleetops
EXPOSE 8080

ENTRYPOINT ["sh", "-c", "java -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom -jar app.jar"]
