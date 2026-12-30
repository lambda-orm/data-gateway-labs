# The family comparison runs as performance: the same volume of data, and a container for each query of each variant
. "$COMMON/performance.sh"

family_usage() {
  echo "  --fresh          load the data again, instead of using the ones of the last run"
  echo "  --latency <ms>   a network between the program and the servers: each round trip takes these milliseconds more"
  echo "  --near-gateway   with --latency: the gateway is next to the program, and only the database is far"
  echo "  --quick          only check the results: one execution without a warm-up, its times say nothing"
}

family_option() {
  case $1 in
    --fresh) fresh=1 ;;
    --quick) export QUICK=1 ;;
    --near-gateway) near_gateway=1 ;;
    --latency)
      if ! [[ ${2:-} =~ ^[0-9]+(\.[0-9]+)?$ ]]; then echo "--latency needs milliseconds" >&2; exit 2; fi
      latency=$2 shift_by=2; return ;;
    *) return 1 ;;
  esac
  shift_by=1
}

# A processor with fast and slow cores (cpu_core and cpu_atom of Intel) gives the same query twice the time, by the ones
# it gets: each container has its own fast cores. Without them, or with less than 16 threads, Linux chooses
if [ "$(cat /sys/devices/cpu_core/cpus 2> /dev/null)" = 0-15 ]; then
  export CPUSET_DATABASE=0-7 CPUSET_GATEWAY=8-11 CPUSET_PROGRAM=12-15
fi

latency='' near_gateway='' network=''

family_check() {
  if [ -n "$near_gateway" ] && [ -z "$latency" ]; then echo "--near-gateway needs --latency" >&2; return 1; fi
}

# a test that writes has its own data: the ones of the volume of the others are only read
if grep -q '^queries: writes' "$TEST_DIR/lab.yaml"; then volume() { echo "dgw-test-tpch-writes-sf$sf"; }; fi

# delays what a container answers: all of it, except what the filter of tc says
delay() {
  local container; container=$(docker compose ps -q "$1")
  docker run --rm --network "container:$container" --cap-add NET_ADMIN --user 0:0 data-gateway-labs/test-tools sh -ec "
    tc qdisc add dev eth0 root handle 1: prio bands 4 priomap $2
    tc qdisc add dev eth0 parent 1:4 handle 40: netem delay ${latency}ms limit 100000
    $3"
}

# With the gateway next to the database, its answers and the ones that the database gives to others than the gateway are late.
# With the gateway next to the program, all the answers of the database
add_latency() {
  local all='3 3 3 3 3 3 3 3 3 3 3 3 3 3 3 3' none='1 1 1 1 1 1 1 1 1 1 1 1 1 1 1 1' gateway
  if [ -n "$near_gateway" ]; then
    delay database "$all" '' || return 1
    network="$latency ms between the database and the others (the gateway is next to the program)"
  else
    gateway=$(docker inspect --format '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "$(docker compose ps -q gateway)")
    delay database "$all" "tc filter add dev eth0 parent 1: protocol ip prio 1 u32 match ip dst $gateway/32 flowid 1:1" || return 1
    delay gateway "$none" "tc filter add dev eth0 parent 1: protocol ip prio 1 u32 match ip sport 9291 0xffff flowid 1:4" || return 1
    network="$latency ms between the program and the others (the gateway is next to the database)"
  fi
  log "the network: $network"
}

eval "$(declare -f run_cases | sed '1s/run_cases/run_each_case/')"
run_cases() {
  if [ -n "$latency" ] && ! add_latency; then status='setup failed'; return 1; fi
  run_each_case
}
