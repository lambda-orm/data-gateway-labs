FROM python:3.12-slim
ARG CLIENT_VERSION=0.8.0
ARG SQLALCHEMY_VERSION=2.1.10
ARG PSYCOPG_VERSION=3.3.11
RUN pip install --no-cache-dir --root-user-action=ignore lambdaorm-data-gateway-client==${CLIENT_VERSION} \
  sqlalchemy==${SQLALCHEMY_VERSION} "psycopg[binary]==${PSYCOPG_VERSION}"
WORKDIR /app
COPY *.py ./
RUN python -m compileall -q .
ENV PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1
ENV CLIENT="lambdaorm-data-gateway-client ${CLIENT_VERSION}, SQLAlchemy ${SQLALCHEMY_VERSION} with psycopg ${PSYCOPG_VERSION} (Python 3.12)"
CMD ["python", "main.py"]
