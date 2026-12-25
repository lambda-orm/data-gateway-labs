FROM mcr.microsoft.com/dotnet/sdk:8.0 AS build
ARG CLIENT_VERSION=0.10.0
WORKDIR /src
RUN dotnet new console -n app -o . > /dev/null && dotnet add package LambdaOrm.DataGateway.Client -v ${CLIENT_VERSION} > /dev/null
COPY Program.cs .
RUN dotnet publish -c Release -o /app -v quiet --nologo

FROM mcr.microsoft.com/dotnet/runtime:8.0
ARG CLIENT_VERSION=0.10.0
COPY --from=build /app /app
ENV CLIENT="LambdaOrm.DataGateway.Client ${CLIENT_VERSION} (.NET 8)"
CMD ["dotnet", "/app/app.dll"]
