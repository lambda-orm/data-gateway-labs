FROM rust:1.99-slim-bookworm AS build
RUN apt-get update -qq && apt-get install -qq -y pkg-config libssl-dev libpq-dev > /dev/null
# few jobs, so that the build does not take the memory of the machine
ENV CARGO_BUILD_JOBS=4
WORKDIR /src
# the versions are the ones of Cargo.toml and Cargo.lock. The dependencies are a layer of their own
COPY Cargo.toml Cargo.lock ./
RUN mkdir src && echo 'fn main() {}' > src/main.rs && cargo build --release --locked -q
COPY src src
RUN touch src/main.rs && cargo build --release --locked -q

FROM debian:bookworm-slim
RUN apt-get update -qq && apt-get install -qq -y ca-certificates libssl3 libpq5 > /dev/null
COPY --from=build /src/target/release/app /app
ENV CLIENT="lambdaorm-data-gateway-client 0.13.0, lambdaorm 0.3.11, Diesel 2.4.1, SeaORM 2.0.4 (Rust 1.99)"
CMD ["/app"]
