FROM rust:1-slim AS build
ARG CLIENT_VERSION=0.10.0
RUN apt-get update -qq && apt-get install -qq -y pkg-config libssl-dev > /dev/null
WORKDIR /src
RUN cargo init --name app -q . && cargo add -q lambdaorm-data-gateway-client@=${CLIENT_VERSION} serde_json \
  && cargo add -q serde --features derive && cargo add -q jiff --features serde \
  && cargo add -q tokio --features macros,rt-multi-thread && cargo build --release -q
COPY src src
RUN touch src/main.rs && cargo build --release -q

FROM debian:trixie-slim
ARG CLIENT_VERSION=0.10.0
RUN apt-get update -qq && apt-get install -qq -y ca-certificates libssl3t64 > /dev/null
COPY --from=build /src/target/release/app /app
ENV CLIENT="lambdaorm-data-gateway-client ${CLIENT_VERSION} (Rust)"
CMD ["/app"]
