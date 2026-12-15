#!/usr/bin/env bash
# Define el propietario inicial en app.env (solo se usa con la tabla de usuarios vacía). Lee la clave de stdin; no queda en el repo.
# Uso: printf '%s' 'clave' | bootstrap-owner.sh <usuario>
set -euo pipefail
ENVF="$HOME/.config/evtc-tasktracker/app.env"
umask 077; mkdir -p "$(dirname "$ENVF")"; touch "$ENVF"
HASH="$(python3 -I -c "import bcrypt,sys; print(bcrypt.hashpw(sys.stdin.read().encode(), bcrypt.gensalt(12)).decode())")"
sed -i '/^TASKTRACKER_USER=/d;/^TASKTRACKER_PASSWORD_HASH=/d' "$ENVF"
# systemd EnvironmentFile: el hash lleva $ y se entrecomilla con comillas simples
printf "TASKTRACKER_USER=%s\nTASKTRACKER_PASSWORD_HASH='%s'\n" "$1" "$HASH" >> "$ENVF"
