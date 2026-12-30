# The image of the tools of the tests: dgw, DuckDB (with its TPC-H generator) and Python. The programs are not in it:
# compose mounts them from this folder, so changing one does not build the image again.
FROM golang:1.25-alpine AS dgw
ARG DGW_VERSION=v0.7.0
RUN CGO_ENABLED=0 go install github.com/lambda-orm/data-gateway/packages/cli/cmd/dgw@${DGW_VERSION}

FROM python:3.12-slim
# tc: the latency of the comparison
RUN apt-get update -qq && apt-get install -y -qq --no-install-recommends iproute2 > /dev/null && rm -rf /var/lib/apt/lists/*
RUN pip install --no-cache-dir --root-user-action=ignore duckdb==2.0.1 pyyaml==6.0.5
# the extension is installed here: a run needs no network
RUN python -c "import duckdb; duckdb.connect(config={'extension_directory': '/opt/duckdb'}).execute('install tpch')" \
  && chmod -R a+rX /opt/duckdb
COPY --from=dgw /go/bin/dgw /usr/local/bin/dgw
# the steps run as the user of the machine, who has no home here
ENV HOME=/tmp PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1
WORKDIR /tools
