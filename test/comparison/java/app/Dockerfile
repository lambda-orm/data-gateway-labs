FROM maven:3.9-eclipse-temurin-21 AS build
ARG CLIENT_VERSION=0.12.0
ARG JPA_VERSION=0.5.0
ARG HIBERNATE_VERSION=7.4.18.Final
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B -Dclient.version=${CLIENT_VERSION} -Djpa.version=${JPA_VERSION} -Dhibernate.version=${HIBERNATE_VERSION} \
  dependency:copy-dependencies -DoutputDirectory=/app/lib
COPY src src
RUN mvn -q -B -Dclient.version=${CLIENT_VERSION} -Djpa.version=${JPA_VERSION} -Dhibernate.version=${HIBERNATE_VERSION} \
  compile && cp -r target/classes /app/classes

FROM eclipse-temurin:21-jre
ARG CLIENT_VERSION=0.12.0
ARG JPA_VERSION=0.5.0
ARG HIBERNATE_VERSION=7.4.18.Final
COPY --from=build /app /app
ENV CLIENT="data-gateway-client ${CLIENT_VERSION}, data-gateway-jpa-3.2 ${JPA_VERSION}, Hibernate ${HIBERNATE_VERSION} (Java 21)"
CMD ["java", "-XX:MaxRAMPercentage=75", "-cp", "/app/classes:/app/lib/*", "app.Main"]
