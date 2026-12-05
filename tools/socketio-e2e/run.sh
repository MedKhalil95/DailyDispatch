#!/usr/bin/env bash
# End-to-end check of the realtime layer with the REAL browser client library, over both transports.
# Needs: JDK 21 (javac) and Node. No Spring, database or Maven required.
set -euo pipefail
cd "$(dirname "$0")"
HUB=../../dispatch-app/src/main/java/com/dailydispatch/dispatch/realtime/SocketIoHub.java

[ -d node_modules ] || npm install --no-audit --no-fund >/dev/null
rm -rf out && mkdir out
javac -d out "$HUB" Harness.java

for transport in websocket polling; do
  echo "== $transport =="
  java -Dfile.encoding=UTF-8 -cp out Harness > harness.log 2>&1 &
  server=$!
  for _ in $(seq 1 50); do grep -q '^PORT' harness.log 2>/dev/null && break; sleep 0.1; done
  node client.js "$(awk '/^PORT/{print $2}' harness.log)" "$transport"
  wait "$server" || true
  grep -q 'CONNECTIONS_AT_END 0' harness.log || { echo "connections leaked"; exit 1; }
done
rm -rf out harness.log
echo "OK: both transports delivered every event and cleaned up."
