# The family comparison runs as performance: the same volume of data, and a container for each query of each variant
. "$COMMON/performance.sh"

family_usage() {
  echo "  --fresh          load the data again, instead of using the ones of the last run"
  echo "  --quick          only check the results: one execution without a warm-up, its times say nothing"
}

family_option() {
  case $1 in
    --fresh) fresh=1 ;;
    --quick) export QUICK=1 ;;
    *) return 1 ;;
  esac
  shift_by=1
}

# A processor with fast and slow cores (cpu_core and cpu_atom of Intel) gives the same query twice the time, by the ones
# it gets: each container has its own fast cores. Without them, or with less than 16 threads, Linux chooses
if [ "$(cat /sys/devices/cpu_core/cpus 2> /dev/null)" = 0-15 ]; then
  export CPUSET_DATABASE=0-7 CPUSET_GATEWAY=8-11 CPUSET_PROGRAM=12-15
fi
