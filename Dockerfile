# MockX 后端多模块镜像构建：reactor 含 mockx-common + mockx-service（JDK 21）
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml ./
COPY mockx-common/pom.xml mockx-common/
COPY mockx-service/pom.xml mockx-service/
RUN mvn -q -B dependency:go-offline || true
COPY mockx-common/ mockx-common/
COPY mockx-service/ mockx-service/
RUN mvn -q -B clean package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/mockx-service/target/mockx-service.jar app.jar
EXPOSE 9878
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
