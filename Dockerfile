# Builds the app, then runs it on a small Java image.
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src src
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/ustad-*.jar app.jar
# A hosting site gives the port in PORT. Uploaded videos and voices go to /app/data:
# connect a volume there, or they are gone after the next deployment.
ENV HOST=0.0.0.0 DATA_DIR=/app/data
CMD ["java", "-XX:MaxRAMPercentage=70", "-jar", "app.jar"]
