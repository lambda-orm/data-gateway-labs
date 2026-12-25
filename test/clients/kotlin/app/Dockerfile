FROM gradle:8-jdk21 AS build
ARG CLIENT_VERSION=0.10.0
WORKDIR /src
COPY settings.gradle.kts build.gradle.kts ./
RUN gradle -q --no-daemon -PclientVersion=${CLIENT_VERSION} dependencies > /dev/null
COPY src src
RUN gradle -q --no-daemon -PclientVersion=${CLIENT_VERSION} installDist

FROM eclipse-temurin:21-jre
ARG CLIENT_VERSION=0.10.0
COPY --from=build /src/build/install/app /app
ENV CLIENT="data-gateway-client ${CLIENT_VERSION} (Kotlin 2.1, Java 21)"
CMD ["/app/bin/app"]
