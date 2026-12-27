# Stage 1: Build aplikasi menggunakan Maven & Java 17
FROM maven:3.9.6-eclipse-temurin-17 AS build
WORKDIR /app

# Salin pom.xml dan kod sumber
COPY pom.xml .
COPY src ./src

# Bina fail .jar (langkau test supaya deploy lebih laju)
RUN mvn clean package -DskipTests

# Stage 2: Jalankan fail .jar yang telah dibina
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

# Salin fail .jar dari Stage 1
COPY --from=build /app/target/*.jar app.jar

# Dedahkan port (Render/Railway akan tetapkan $PORT secara automatik)
EXPOSE 8080

# Jalankan aplikasi Spring Boot
ENTRYPOINT ["sh", "-c", "java -Dserver.port=${PORT:-8080} -jar app.jar"]