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
RUN mvn -B -pl listing-service -am dependency:go-offline -DexcludeGroupIds=com.auction

# listing-service needs the .proto files: Maven generates the gRPC classes from them
COPY contracts/src contracts/src
COPY listing-service/src listing-service/src

RUN mvn -B -pl listing-service -am clean package -DskipTests

FROM eclipse-temurin:21-jre-jammy

RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*

# Run as an unprivileged user, not root (both ports are above 1024, so no root is needed)
RUN groupadd --system app && useradd --system --gid app --no-create-home app

WORKDIR /app

COPY --from=build --chown=app:app /workspace/listing-service/target/listing-service-*.jar app.jar

USER app

# 8082 = HTTP (GraphQL + /actuator/health), 9082 = gRPC
EXPOSE 8082 9082

ENTRYPOINT ["java", "-jar", "app.jar"]