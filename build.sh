#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────────────────────
# ScaleFlow Build & Run Script
# Usage:
#   ./build.sh           → compile all sources
#   ./build.sh backends  → start 3 backend servers
#   ./build.sh lb        → start load balancer + dashboard API
#   ./build.sh client    → fire 30 test requests (10 concurrent)
#   ./build.sh client 50 20  → 50 requests, 20 concurrent threads
#   ./build.sh all       → start backends + lb (in background)
# ─────────────────────────────────────────────────────────────────────────────

SRC_DIR="src/main/java"
OUT_DIR="out"
MAIN_PKG="com.scaleflow"

RED='\033[0;31m'; GREEN='\033[0;32m'; CYAN='\033[0;36m'; NC='\033[0m'

log()  { echo -e "${CYAN}[build]${NC} $1"; }
ok()   { echo -e "${GREEN}[  OK ]${NC} $1"; }
fail() { echo -e "${RED}[FAIL ]${NC} $1"; exit 1; }

# ── Compile ────────────────────────────────────────────────────────
compile() {
  log "Compiling ScaleFlow sources…"
  mkdir -p "$OUT_DIR"
  find "$SRC_DIR" -name "*.java" > /tmp/sources.txt
  javac -d "$OUT_DIR" @/tmp/sources.txt 2>&1
  if [ $? -ne 0 ]; then fail "Compilation failed."; fi
  ok "Compiled successfully → $OUT_DIR/"
}

# ── Run targets ────────────────────────────────────────────────────
case "${1:-compile}" in
  compile|"")
    compile ;;

  backends)
    compile
    log "Starting 3 backend servers on ports 9001, 9002, 9003…"
    java -cp "$OUT_DIR" ${MAIN_PKG}.server.BackendServerRunner ;;

  lb)
    compile
    log "Starting Load Balancer on port 8080 | Dashboard API on port 8081…"
    log "Open dashboard/index.html in your browser"
    java -cp "$OUT_DIR" ${MAIN_PKG}.balancer.LoadBalancer ;;

  client)
    compile
    REQS="${2:-30}"
    CONC="${3:-10}"
    log "Firing $REQS requests with concurrency $CONC…"
    java -cp "$OUT_DIR" ${MAIN_PKG}.client.ClientRunner "$REQS" "$CONC" ;;

  all)
    compile
    log "Starting all components…"
    java -cp "$OUT_DIR" ${MAIN_PKG}.server.BackendServerRunner &
    BACKEND_PID=$!
    sleep 1
    java -cp "$OUT_DIR" ${MAIN_PKG}.balancer.LoadBalancer &
    LB_PID=$!
    ok "Backends PID: $BACKEND_PID | Load Balancer PID: $LB_PID"
    log "Open dashboard/index.html in your browser"
    log "Press Ctrl+C to stop all."
    trap "kill $BACKEND_PID $LB_PID 2>/dev/null; exit" INT TERM
    wait ;;

  *)
    echo "Usage: ./build.sh [compile|backends|lb|client|all] [args…]" ;;
esac
