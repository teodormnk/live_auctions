FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /workspace

COPY pom.xml .
COPY contracts/pom.xml contracts/pom.xml
COPY discovery-server/pom.xml discovery-server/pom.xml
COPY listing-service/pom.xml listing-service/pom.xml
COPY bidding-service/pom.xml bidding-service/pom.xml
COPY api-gateway/pom.xml api-gateway/pom.xml
COPY notification-service/pom.xml notification-service/pom.xml
COPY auth-service/pom.xml auth-service/pom.xml
COPY payment-service/pom.xml payment-service/pom.xml

# com.auction:contracts is built below from source, so don't try to download it here
RUN mvn -B -pl notification-service -am dependency:go-offline -DexcludeGroupIds=com.auction

# notification-service needs the .proto files: Maven generates the gRPC client classes from them
COPY contracts/src contracts/src
COPY notification-service/src notification-service/src

RUN mvn -B -pl notification-service -am clean package -DskipTests

FROM eclipse-temurin:21-jre-jammy

RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY --from=build /workspace/notification-service/target/notification-service-*.jar app.jar

# 8084 = HTTP (GraphQL, WebSocket /ws/notifications, /actuator/health)
EXPOSE 8084

ENTRYPOINT ["java", "-jar", "app.jar"]
