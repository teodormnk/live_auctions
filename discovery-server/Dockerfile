FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /workspace

COPY pom.xml .
COPY discovery-server/pom.xml discovery-server/pom.xml
COPY listing-service/pom.xml listing-service/pom.xml
COPY bidding-service/pom.xml bidding-service/pom.xml
COPY api-gateway/pom.xml api-gateway/pom.xml
COPY notification-service/pom.xml notification-service/pom.xml
COPY auth-service/pom.xml auth-service/pom.xml
COPY payment-service/pom.xml payment-service/pom.xml
COPY contracts/pom.xml contracts/pom.xml

RUN mvn -B -pl discovery-server -am dependency:go-offline

COPY discovery-server/src discovery-server/src

RUN mvn -B -pl discovery-server -am clean package -DskipTests

FROM eclipse-temurin:21-jre-jammy

RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY --from=build /workspace/discovery-server/target/discovery-server-*.jar app.jar

EXPOSE 8761

ENTRYPOINT ["java", "-jar", "app.jar"]