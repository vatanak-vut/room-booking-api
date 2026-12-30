# Build stage: full JDK, makes the jar
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
# Tests already run on GitHub Actions
RUN ./mvnw -B package -DskipTests

# Run stage: only the JRE and the jar
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/room-booking-0.0.1-SNAPSHOT.jar app.jar
# Do not run as root
USER 1000
# Free servers have little memory
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "app.jar"]
