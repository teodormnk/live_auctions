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

RUN mvn -B -pl bidding-service -am dependency:go-offline

COPY bidding-service/src bidding-service/src
COPY contracts/src contracts/src

RUN mvn -B -pl bidding-service -am clean package -DskipTests

FROM eclipse-temurin:21-jre-jammy

RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY --from=build /workspace/bidding-service/target/bidding-service-*.jar app.jar

EXPOSE 8083

ENTRYPOINT ["java", "-jar", "app.jar"]
