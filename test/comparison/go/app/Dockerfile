FROM golang:1.25-alpine AS build
ARG CLIENT_VERSION=v0.16.0
ARG GORM_VERSION=v1.31.2
ARG DRIVER_VERSION=v1.6.3
WORKDIR /src
RUN go mod init app && go get github.com/lambda-orm/data-gateway/packages/client-go@${CLIENT_VERSION} gorm.io/gorm@${GORM_VERSION} \
  gorm.io/driver/postgres@${DRIVER_VERSION}
COPY *.go ./
RUN go mod tidy && CGO_ENABLED=0 go build -o /app .

FROM alpine:3.21
ARG CLIENT_VERSION=v0.16.0
ARG GORM_VERSION=v1.31.2
COPY --from=build /app /app
ENV CLIENT="client-go ${CLIENT_VERSION}, GORM ${GORM_VERSION} with pgx (Go 1.25)"
CMD ["/app"]
