FROM mcr.microsoft.com/dotnet/sdk:10.0 AS build
ARG CLIENT_VERSION=0.13.0
ARG EFCORE_VERSION=10.0.16
ARG NPGSQL_VERSION=10.0.4
WORKDIR /src
RUN dotnet new console -n app -o . > /dev/null && dotnet add package LambdaOrm.DataGateway.Client -v ${CLIENT_VERSION} > /dev/null \
  && dotnet add package Microsoft.EntityFrameworkCore.Relational -v ${EFCORE_VERSION} > /dev/null \
  && dotnet add package Npgsql.EntityFrameworkCore.PostgreSQL -v ${NPGSQL_VERSION} > /dev/null
COPY *.cs ./
RUN dotnet publish -c Release -o /app -v quiet --nologo

FROM mcr.microsoft.com/dotnet/runtime:10.0
ARG CLIENT_VERSION=0.13.0
ARG EFCORE_VERSION=10.0.16
ARG NPGSQL_VERSION=10.0.4
COPY --from=build /app /app
ENV CLIENT="LambdaOrm.DataGateway.Client ${CLIENT_VERSION}, EF Core ${EFCORE_VERSION} with Npgsql ${NPGSQL_VERSION} (.NET 10)"
CMD ["dotnet", "/app/app.dll"]
