FROM maven:3.9-eclipse-temurin-21 AS build
ARG CLIENT_VERSION=0.10.0
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B -Dclient.version=${CLIENT_VERSION} dependency:copy-dependencies -DoutputDirectory=/app/lib
COPY src src
RUN mvn -q -B -Dclient.version=${CLIENT_VERSION} compile && cp -r target/classes /app/classes

FROM eclipse-temurin:21-jre
ARG CLIENT_VERSION=0.10.0
COPY --from=build /app /app
ENV CLIENT="data-gateway-client ${CLIENT_VERSION} (Java 21)"
CMD ["java", "-cp", "/app/classes:/app/lib/*", "app.Main"]
