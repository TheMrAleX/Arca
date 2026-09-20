#!/usr/bin/env bash
# Como `flutter run`: compila, instala en el móvil conectado, abre la app y enseña sus logs.
#   scripts/run.sh            → debug
#   scripts/run.sh release    → release (optimizada; firmada con tu clave o con la de debug)
set -euo pipefail
cd "$(dirname "$0")/.."
MODE=${1:-debug}
ADB=${ADB:-$HOME/Android/Sdk/platform-tools/adb}
case "$MODE" in
  debug) ./gradlew installDebug ;;
  release) ./gradlew installRelease ;;
  *) echo "Uso: $0 [debug|release]"; exit 1 ;;
esac
"$ADB" shell am start -n com.themralex.arca/.MainActivity >/dev/null
sleep 1
PID=$("$ADB" shell pidof com.themralex.arca || true)
if [ -n "$PID" ]; then
  echo "── logs de Arca (Ctrl+C para salir; la app sigue abierta) ──"
  exec "$ADB" logcat --pid="$PID" -v color
fi
