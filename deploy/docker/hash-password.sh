#!/usr/bin/env bash
# Genera el hash BCrypt de la clave del propietario inicial (usa htpasswd de la imagen httpd; sin instalar nada).
# Uso: deploy/docker/hash-password.sh   (pide la clave por teclado, sin eco)
set -euo pipefail
read -r -s -p "Clave: " PW; echo >&2
read -r -s -p "Repita: " PW2; echo >&2
[ "$PW" = "$PW2" ] || { echo "No coinciden" >&2; exit 1; }
HASH="$(printf '%s' "$PW" | docker run --rm -i httpd:2.4-alpine htpasswd -niBC 12 '' | tr -d ':\n')"
echo "TASKTRACKER_PASSWORD_HASH='$HASH'"
