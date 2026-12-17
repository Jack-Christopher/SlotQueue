#!/usr/bin/env bash
# Prueba el invariante: exactamente 1 hold activo por slot bajo concurrencia.
# Sale con codigo distinto de 0 si el recuento no es 1.
set -euo pipefail

cd "$(dirname "$0")/.."

echo "== Ejecutando prueba de invariante de un cupo, un hold =="
./mvnw -q test -Dtest=HoldConcurrencyTest#exactlyOneHoldUnder50Threads

RESULT=$?
if [ "$RESULT" -ne 0 ]; then
    echo "FALLO: el invariante de un hold activo no se cumplio"
    exit 1
fi

echo "OK: exactamente 1 hold activo (el resto 409). Invariante verificado."
exit 0
