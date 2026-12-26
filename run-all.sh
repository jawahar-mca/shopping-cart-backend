#!/usr/bin/env bash
set -euo pipefail

# Single-terminal runner for all 5 shopping-cart-backend Spring Boot microservices.
# Usage:
#   ./run-all.sh start          # Start Postgres (Docker) + all 5 apps sequentially (default)
#   ./run-all.sh stop           # Stop all running Java services
#   ./run-all.sh restart        # Stop and start all Java services
#   ./run-all.sh status         # Show running status, PIDs, ports, health, Swagger URLs
#   ./run-all.sh logs [service] # Tail logs for one service or all services
#   ./run-all.sh build          # Build all 5 services (skipping tests for speed)

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
RUN_DIR="${ROOT_DIR}/.run"
PID_DIR="${RUN_DIR}/pids"
LOG_DIR="${RUN_DIR}/logs"
mkdir -p "${PID_DIR}" "${LOG_DIR}"

# Load optional root .env if present
if [[ -f "${ROOT_DIR}/.env" ]]; then
  set -a
  # shellcheck disable=SC1091
  source "${ROOT_DIR}/.env"
  set +a
fi

# Ordered startup sequence: domain services first, gateway last.
SERVICES=(
  "product-service:8081"
  "inventory-service:8082"
  "cart-service:8083"
  "order-service:8084"
  "api-gateway:8080"
)

detect_java() {
  if [[ -n "${JAVA_HOME:-}" && -x "${JAVA_HOME}/bin/java" ]]; then
    return
  fi
  if command -v /usr/libexec/java_home >/dev/null 2>&1; then
    local detected
    detected="$(/usr/libexec/java_home -v 25 2>/dev/null || /usr/libexec/java_home 2>/dev/null || true)"
    if [[ -n "${detected}" && -x "${detected}/bin/java" ]]; then
      export JAVA_HOME="${detected}"
      export PATH="${JAVA_HOME}/bin:${PATH}"
      return
    fi
  fi
  for candidate in /opt/homebrew/opt/openjdk@25 /opt/homebrew/opt/openjdk /usr/local/opt/openjdk@25; do
    if [[ -x "${candidate}/bin/java" ]]; then
      export JAVA_HOME="${candidate}"
      export PATH="${JAVA_HOME}/bin:${PATH}"
      return
    fi
  done
  echo "ERROR: Could not locate Java 25 JDK. Set JAVA_HOME and retry." >&2
  exit 1
}

start_postgres() {
  if ! command -v docker >/dev/null 2>&1; then
    echo "NOTE: Docker not found on PATH; assuming PostgreSQL is already running on localhost:5432."
    return
  fi
  if [[ -f "${ROOT_DIR}/docker/docker-compose.yml" ]]; then
    echo "==> Ensuring PostgreSQL container is running..."
    docker compose -f "${ROOT_DIR}/docker/docker-compose.yml" up -d
    for i in $(seq 1 20); do
      if docker exec shopping-cart-pg pg_isready -U "${POSTGRES_USER:-postgres}" -d "${POSTGRES_DB:-shopping_db}" >/dev/null 2>&1; then
        echo "    PostgreSQL is ready."
        return
      fi
      sleep 1
    done
    echo "WARNING: PostgreSQL health check timed out; continuing anyway."
  fi
}

is_running() {
  local service="$1"
  local pid_file="${PID_DIR}/${service}.pid"
  [[ -f "${pid_file}" ]] && kill -0 "$(cat "${pid_file}")" >/dev/null 2>&1
}

wait_for_health() {
  local service="$1"
  local port="$2"
  local timeout="${3:-90}"
  local url="http://localhost:${port}/actuator/health"

  printf "    Waiting for %s (%s) " "${service}" "${url}"
  for i in $(seq 1 "${timeout}"); do
    if ! is_running "${service}"; then
      echo " FAILED (process exited early)"
      echo "    Last 25 lines of ${LOG_DIR}/${service}.log:"
      tail -n 25 "${LOG_DIR}/${service}.log" || true
      return 1
    fi
    if curl -fsS "${url}" 2>/dev/null | grep -q '"status":"UP"'; then
      echo " UP (${i}s)"
      return 0
    fi
    printf "."
    sleep 1
  done
  echo " TIMEOUT after ${timeout}s"
  return 1
}

start_service() {
  local service="$1"
  local port="$2"

  if is_running "${service}"; then
    echo "==> ${service} is already running (PID $(cat "${PID_DIR}/${service}.pid"), port ${port})."
    return 0
  fi

  echo "==> Starting ${service} on port ${port}..."
  local svc_dir="${ROOT_DIR}/${service}"
  local log_file="${LOG_DIR}/${service}.log"
  : > "${log_file}"

  # Prefer spring-boot:run so DevTools hot reload stays active locally.
  (
    cd "${svc_dir}"
    nohup ./mvnw -q spring-boot:run >> "${log_file}" 2>&1 &
    echo $! > "${PID_DIR}/${service}.pid"
  )

  wait_for_health "${service}" "${port}" 90
}

stop_service() {
  local service="$1"
  local pid_file="${PID_DIR}/${service}.pid"
  if [[ ! -f "${pid_file}" ]]; then
    echo "    ${service}: not running"
    return 0
  fi
  local pid
  pid="$(cat "${pid_file}")"
  if kill -0 "${pid}" >/dev/null 2>&1; then
    echo "==> Stopping ${service} (PID ${pid})..."
    # Kill child java process started by mvnw spring-boot:run as well.
    pkill -TERM -P "${pid}" >/dev/null 2>&1 || true
    kill -TERM "${pid}" >/dev/null 2>&1 || true
    for _ in $(seq 1 15); do
      if ! kill -0 "${pid}" >/dev/null 2>&1; then
        break
      fi
      sleep 1
    done
    if kill -0 "${pid}" >/dev/null 2>&1; then
      pkill -KILL -P "${pid}" >/dev/null 2>&1 || true
      kill -KILL "${pid}" >/dev/null 2>&1 || true
    fi
  fi
  rm -f "${pid_file}"
}

print_status() {
  printf "\n%-20s %-8s %-8s %-10s %s\n" "SERVICE" "PORT" "PID" "STATUS" "SWAGGER UI"
  printf "%-20s %-8s %-8s %-10s %s\n" "-------" "----" "---" "------" "----------"
  for entry in "${SERVICES[@]}"; do
    local service="${entry%%:*}"
    local port="${entry##*:}"
    local pid="-"
    local status="STOPPED"
    if is_running "${service}"; then
      pid="$(cat "${PID_DIR}/${service}.pid")"
      if curl -fsS "http://localhost:${port}/actuator/health" 2>/dev/null | grep -q '"status":"UP"'; then
        status="UP"
      else
        status="STARTING"
      fi
    fi
    printf "%-20s %-8s %-8s %-10s %s\n" \
      "${service}" "${port}" "${pid}" "${status}" "http://localhost:${port}/swagger-ui.html"
  done
  echo ""
}

build_all() {
  detect_java
  for entry in "${SERVICES[@]}"; do
    local service="${entry%%:*}"
    echo "==> Building ${service}..."
    (cd "${ROOT_DIR}/${service}" && ./mvnw -B clean package -DskipTests)
  done
  echo "All services built successfully."
}

cmd="${1:-start}"
case "${cmd}" in
  start)
    detect_java
    start_postgres
    for entry in "${SERVICES[@]}"; do
      service="${entry%%:*}"
      port="${entry##*:}"
      start_service "${service}" "${port}"
    done
    print_status
    echo "Logs: ${LOG_DIR}/<service>.log"
    echo "Tail all logs: ./run-all.sh logs"
    echo "Stop all apps: ./run-all.sh stop"
    ;;
  stop)
    for (( idx=${#SERVICES[@]}-1 ; idx>=0 ; idx-- )); do
      service="${SERVICES[idx]%%:*}"
      stop_service "${service}"
    done
    echo "All services stopped."
    ;;
  restart)
    "${BASH_SOURCE[0]}" stop
    "${BASH_SOURCE[0]}" start
    ;;
  status)
    print_status
    ;;
  logs)
    target="${2:-}"
    if [[ -n "${target}" ]]; then
      tail -n 100 -f "${LOG_DIR}/${target}.log"
    else
      tail -n 40 -f "${LOG_DIR}"/*.log
    fi
    ;;
  build)
    build_all
    ;;
  *)
    echo "Usage: $0 {start|stop|restart|status|logs [service]|build}" >&2
    exit 1
    ;;
esac
