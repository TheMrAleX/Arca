#!/usr/bin/env bash
# Crea la clave de firma (una sola vez) y la sube como secretos del repositorio con gh.
set -euo pipefail
REPO=${1:-TheMrAleX/Arca}
DIR=$HOME/arca-firma
gh auth status >/dev/null
mkdir -p "$DIR"
chmod 700 "$DIR"
if [ ! -f "$DIR/arca.jks" ]; then
  PASS=$(head -c 24 /dev/urandom | od -An -tx1 | tr -d ' \n')
  keytool -genkeypair -keystore "$DIR/arca.jks" -storetype PKCS12 -alias arca \
    -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Arca" \
    -storepass "$PASS" -keypass "$PASS"
  printf '%s' "$PASS" > "$DIR/password.txt"
  chmod 600 "$DIR"/*
fi
base64 "$DIR/arca.jks" | tr -d '\n' | gh secret set KEYSTORE_BASE64 -R "$REPO"
gh secret set KEYSTORE_PASSWORD -R "$REPO" < "$DIR/password.txt"
echo "Listo. Guarda una copia de $DIR fuera del teléfono: sin ella no podrás actualizar la app."
