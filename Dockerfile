FROM maven:3.9-eclipse-temurin-8 AS build
WORKDIR /app
COPY pom.xml ./
COPY mockx-service/pom.xml mockx-service/
RUN mvn -q -B dependency:go-offline || true
COPY mockx-service/ mockx-service/
RUN mvn -q -B clean package -DskipTests

FROM eclipse-temurin:8-jre
WORKDIR /app
COPY --from=build /app/mockx-service/target/mockx.jar app.jar
EXPOSE 9878
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
