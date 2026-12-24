# What the family performance adds to start: its data in a volume, and a container for each query
exclusive=1 fresh=''
volume() { echo "dgw-test-tpch-sf$sf"; }

family_usage() {
  echo "  --fresh          load the data again, instead of using the ones of the last run"
}

family_option() {
  if [ "$1" != --fresh ]; then return 1; fi
  fresh=1 shift_by=1
}

# the file that says that the volume has all the data, of this model
mark() { echo "/data/lab-$(cat "$COMMON/model/lambdaORM.yaml" "$COMMON/tools/prepare.py" | md5sum | cut -c1-12)"; }

before_up() {
  local image; image=$(docker compose config --format json database | sed -n 's/.*"image": "\(.*\)".*/\1/p' | head -1)
  if [ -z "$fresh" ] && docker volume inspect "$(volume)" > /dev/null 2>&1 \
    && docker run --rm -v "$(volume):/data" --entrypoint test "$image" -f "$(mark)"; then
    log "the data are the ones of the volume $(volume)"
    export DATA_READY=1
    return
  fi
  docker volume rm "$(volume)" > /dev/null 2>&1
  docker volume create "$(volume)" > /dev/null
}

# the CPU a service has used, in microseconds
cpu_of() { docker compose exec -T "$1" cat /sys/fs/cgroup/cpu.stat 2> /dev/null | sed -n 's/^usage_usec //p'; }

run_cases() {
  if [ -z "${DATA_READY:-}" ]; then docker compose exec -T database touch "/var/lib/postgresql$(mark)"; fi
  local id number=0 total gateway database begin
  total=$(grep -c '^  "id": ' "$RESULTS_DIR/raw/cases.json")
  for id in $(sed -n 's/^  "id": "\(.*\)",$/\1/p' "$RESULTS_DIR/raw/cases.json"); do
    number=$((number + 1))
    # each query has its process: its memory is the one of the query, and not what the ones before left
    export CASE=$id
    gateway=$(cpu_of gateway) database=$(cpu_of database) begin=$(date +%H:%M:%S)
    log "[$number/$total] $id"
    step run
    if [ "$status" = stopped ]; then return 1; fi
    echo "{\"id\": \"$id\", \"begin\": \"$begin\", \"end\": \"$(date +%H:%M:%S)\", \"gatewayMs\": $((($(cpu_of gateway) - gateway) / 1000)), \"databaseMs\": $((($(cpu_of database) - database) / 1000))}" \
      >> "$RESULTS_DIR/raw/usage.jsonl"
  done
}
