FROM python:3.12-slim
ARG CLIENT_VERSION=0.5.0
RUN pip install --no-cache-dir --root-user-action=ignore lambdaorm-data-gateway-client==${CLIENT_VERSION}
WORKDIR /app
COPY main.py .
ENV PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1 CLIENT="lambdaorm-data-gateway-client ${CLIENT_VERSION} (Python 3.12)"
CMD ["python", "main.py"]
