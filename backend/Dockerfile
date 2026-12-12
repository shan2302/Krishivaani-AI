# ----------Stage 1: Build the application ---------
FROM maven:3.9-eclipse-temurin-21-alpine AS builder
WORKDIR /app

# Copy pom.xml first ( layer cache - only re-downloads deps if pom changes )
COPY pom.xml ./

RUN mvn dependency:go-offline -B -q

# Copy source and build ( skip tests - tests run in CI, not in Docker build )
COPY src ./src
ENV MAVEN_OPTS="-Djava.net.preferIPv4Stack=true"
RUN mvn package -DskipTests -B -q

# ----------Stage 2: Run the application ---------
FROM eclipse-temurin:21-jre-alpine

RUN apk add --no-cache espeak-ng

WORKDIR /app

# Copy only the final JAR from the build stage
COPY --from=builder /app/target/*.jar app.jar

# Expose the default Spring Boot port
EXPOSE 8080

#Run the application - env vars [DB_URL, DB_USERNAME, DB_PASSWORD] are passed at runtime
ENTRYPOINT ["java", "-jar", "app.jar"]