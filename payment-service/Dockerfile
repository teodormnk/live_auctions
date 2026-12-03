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

RUN mvn -B -pl payment-service -am dependency:go-offline

COPY payment-service/src payment-service/src

RUN mvn -B -pl payment-service -am clean package -DskipTests

FROM eclipse-temurin:21-jre-jammy

RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY --from=build /workspace/payment-service/target/payment-service-*.jar app.jar

# 8085 = HTTP (GraphQL /api/payments/graphql, Stripe webhook, /actuator/health)
EXPOSE 8085

ENTRYPOINT ["java", "-jar", "app.jar"]
