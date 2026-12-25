# What the family concurrency adds to start: the replicas of the gateway behind HAProxy, and the steps of load
exclusive=1
setting() { sed -n "s/^$1: *\"\{0,1\}\([^\"# ]*\).*/\1/p" "$TEST_DIR/lab.yaml"; }
replicas=$(setting replicas) steps=$(setting steps) seconds=$(setting seconds) mix=$(setting mix) pool=$(setting pool)
MAX_CONNECTIONS=200
export MAX_CONNECTIONS

family_usage() {
  cat <<TEXT
  --replicas <n,n> replicas of the gateway (default $replicas)
  --steps <n,n>    calls at the same time of each step (default $steps)
  --seconds <n>    how long each step lasts (default $seconds)
  --mix <mix>      reads, writes, mixed or includes (default $mix)
  --pool <n>       connections to the database of each replica (default $pool)
TEXT
}

family_option() {
  case $1 in --replicas | --steps | --seconds | --mix | --pool) ;; *) return 1 ;; esac
  if [ -z "${2:-}" ]; then return 1; fi
  declare -g "${1#--}=$2"
  shift_by=2
}

most() { tr , '\n' <<< "$1" | sort -n | tail -1; }

family_check() {
  local list='^[1-9][0-9]*(,[1-9][0-9]*)*$' cpus
  if ! [[ $replicas =~ $list && $steps =~ $list && $pool =~ ^[1-9][0-9]*$ && $seconds =~ ^[0-9]+$ ]]; then
    echo "--replicas and --steps are numbers separated by commas; --seconds and --pool, a number" >&2; return 1
  fi
  if [ "$FAMILY/${TEST_DIR##*/}" = concurrency/elastic ] && [[ $replicas != *,* || $steps = *,* ]]; then
    echo "elastic needs two numbers of replicas (from,to) and only one step" >&2; return 1
  fi
  if ! [[ $mix =~ ^(reads|writes|mixed|includes)$ ]]; then echo "--mix is reads, writes, mixed or includes" >&2; return 1; fi
  if [ "$(most "$replicas")" -gt 8 ]; then echo "the balancer takes 8 replicas at most" >&2; return 1; fi
  if [ "$(most "$steps")" -gt 1000 ]; then echo "a step can have 1000 calls at the same time at most" >&2; return 1; fi
  # each replica opens its own pool; PostgreSQL keeps some connections, and the test uses one
  if [ $(($(most "$replicas") * pool)) -gt $((MAX_CONNECTIONS - 10)) ]; then
    echo "$(most "$replicas") replicas with a pool of $pool are more than the $((MAX_CONNECTIONS - 10)) connections of the database" >&2; return 1
  fi
  # the ones compose.yaml gives: 1 to each replica, 12 to the database, 6 to k6 and 2 to HAProxy
  cpus=$(($(most "$replicas") + 20))
  if [ "$cpus" -gt "$(nproc)" ]; then echo "WARNING: the containers can use $cpus CPUs and the machine has $(nproc): the result is not valid" >&2; fi
  export POOL=$pool MIX=$mix STEP_SECONDS=$seconds
}

settings() {
  echo "{\"replicas\": \"$replicas\", \"steps\": \"$steps\", \"seconds\": $seconds, \"mix\": \"$mix\", \"pool\": $pool}" > "$RESULTS_DIR/raw/settings.json"
}

event() { log "$*"; echo "$(now),$1" >> "$RESULTS_DIR/raw/events.csv"; }

# until the balancer sends calls to n replicas, and only to them
balanced() {
  local up=''
  for _ in $(seq 60); do
    up=$(docker compose exec -T balancer wget -qO- 'http://127.0.0.1:8404/;csv' | grep -c '^gateways,gateway[0-9]*,.*,UP,')
    if [ "$up" = "$1" ]; then return; fi
    if [ "$status" = stopped ]; then return 1; fi
    sleep 1
  done
  log "the balancer sees $up replicas, and not $1"
  return 1
}

scale() { run docker compose up -d --no-recreate --wait --scale "gateway=$1" gateway && balanced "$1"; }

balancer() { docker compose exec -T balancer sh -c "echo '$1' | nc 127.0.0.1 9999"; }

# takes a replica out of the balancer. The gateway ends the calls it has when it stops, but it closes its connections at
# once: a call that HAProxy sends at that moment by one of them is lost, with this server and with any other
drain() {
  local ip server
  ip=$(docker inspect --format '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "$1")
  server=$(balancer 'show servers state gateways' | awk -v ip="$ip" '$5 == ip {print $4}')
  balancer "set server gateways/$server state drain" > /dev/null
  sleep 1
}

# each second: the calls of each replica, and the connections of the database
sample_balancer() {
  docker compose exec -T balancer sh -c 'while sleep 1; do echo "time $(date +%s)"; wget -qO- "http://127.0.0.1:8404/;csv" | grep -E "^(# pxname|gateways,gateway)"; done' \
    > "$RESULTS_DIR/raw/balancer.txt" 2> /dev/null &
  docker compose exec -T database psql -qAtF, -U lab -d tpch > "$RESULTS_DIR/raw/connections.csv" 2> /dev/null <<'SQL' &
select extract(epoch from now())::bigint, count(*), count(*) filter (where state <> 'idle')
from pg_stat_activity where datname = 'tpch' and pid <> pg_backend_pid() \watch 1
SQL
}

# <service>-<number>,<CPU used since its start, in microseconds>,<bytes of memory> of each container
cpus() {
  local id
  for id in $(docker compose ps -q gateway database balancer); do
    docker exec "$id" sh -c 'echo "$(sed -n "s/^usage_usec //p" /sys/fs/cgroup/cpu.stat),$(sed -n "s/^anon //p" /sys/fs/cgroup/memory.stat)"' \
      | sed "s/^/$(docker inspect --format '{{.Name}}' "$id" | sed "s|^/$(project)-||"),/"
  done
}

# a step of load, that writes raw/<name>.json
load() {
  export OUT=$1 VUS=$2
  log "$OUT: $VUS calls at the same time"
  local before; before=$(cpus)
  echo "$(now),begin,$OUT" >> "$RESULTS_DIR/raw/steps.csv"
  step run 2>> "$RESULTS_DIR/raw/calls.log"
  local code=$?
  echo "$(now),end,$OUT" >> "$RESULTS_DIR/raw/steps.csv"
  printf 'begin,%s\n' $before > "$RESULTS_DIR/raw/$OUT.usage"
  printf 'end,%s\n' $(cpus) >> "$RESULTS_DIR/raw/$OUT.usage"
  return $code
}

# whether the step answered well, by the limits of lab.yaml
answers() {
  docker compose --profile steps run --rm --no-deps -T report python concurrency.py "$1"
}

ramp() {
  local n vus
  export STEP=0
  for n in ${replicas//,/ }; do
    log "replicas: $n"
    scale "$n" || return 1
    STEP_SECONDS=5 load warmup 10 || return 1
    for vus in ${steps//,/ }; do
      STEP=$((STEP + 1))
      load "step-$n-$vus" "$vus" || return 1
      if ! answers "step-$n-$vus"; then break; fi
    done
  done
}

# the phases of elastic, while k6 calls: replicas that arrive, one that leaves and one that dies
phases() {
  run sleep 3 || return 1
  event start; run sleep "$seconds" || return 1
  event add; scale "$1" && run sleep "$seconds" || return 1
  event remove; drain "$(project)-gateway-$1"; docker stop "$(project)-gateway-$1" > /dev/null; run sleep "$seconds" || return 1
  event kill; docker kill "$(project)-gateway-$(($1 - 1))" > /dev/null; run sleep "$seconds" || return 1
  event end
}

elastic() {
  local from=${replicas%%,*} to=${replicas##*,} loading
  scale "$from" || return 1
  STEP_SECONDS=5 load warmup 10 || return 1
  STEP_SECONDS=$((seconds * 4 + 30)) STEP=1 load elastic "$steps" & loading=$!
  phases "$to"
  docker stop -t 15 "$(project)-run" > /dev/null 2>&1
  wait "$loading"
}

run_cases() {
  settings
  run docker compose --profile steps up -d --quiet-pull balancer || return 1
  sample_balancer 8>&- 9>&-
  case ${TEST_DIR##*/} in
    elastic) elastic ;;
    consistency) scale "$replicas" && VUS=$steps load consistency "$steps" ;;
    *) ramp ;;
  esac
}
