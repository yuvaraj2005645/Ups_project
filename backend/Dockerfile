# syntax=docker/dockerfile:1

# Stage 1: Build executable Spring Boot JAR with Maven + JDK 21
# Build context is the backend/ directory (Render Root Directory: backend).
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app

COPY pom.xml ./pom.xml
COPY src ./src
RUN mvn -B clean package -DskipTests

# Stage 2: Minimal non-root Java 21 runtime image
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S fleetops && adduser -S fleetops -G fleetops
COPY --from=build /app/target/fleetops-backend-0.0.1-SNAPSHOT.jar /app/app.jar
RUN chown fleetops:fleetops /app/app.jar

USER fleetops
ENV PORT=8080
EXPOSE 8080

ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=75.0 -Djava.net.preferIPv4Stack=true -Djava.security.egd=file:/dev/./urandom -Dserver.address=0.0.0.0 -Dserver.port=${PORT:-8080} -jar /app/app.jar"]
