#!/usr/bin/env bash
# Despliegue de TaskTracker (versión independiente) en el servidor. Se ejecuta en el host como el usuario de servicio.
# Uso: deploy.sh <release-dir>   (contiene app.jar, www/ y revision.txt)
# Recursos propios y aislados: base evtc-tasktracker-db (PostgreSQL en contenedor), servicio de usuario
# evtc-tasktracker (API en 127.0.0.1:8095) y contenedor evtc-tasktracker-web (nginx en WEB_BIND:8096).
set -euo pipefail
REL="$(readlink -f "${1:?release dir}")"
BASE="$HOME/.local/share/evtc-tasktracker"
CONF="$HOME/.config/evtc-tasktracker"
ENVF="$CONF/app.env"
WEB_BIND="${WEB_BIND:-0.0.0.0}"  # LAN; la API (8095) sigue solo en 127.0.0.1
mkdir -p "$BASE/releases" "$CONF" "$HOME/.config/systemd/user"
chmod 700 "$CONF"

# --- Secretos: se generan una sola vez y quedan fuera del repositorio ---
if ! grep -q "^TASKTRACKER_DB_PASSWORD=" "$ENVF" 2>/dev/null; then
  umask 077
  DBPASS="$(openssl rand -hex 24)"
  {
    echo "TASKTRACKER_DB_URL=jdbc:postgresql://127.0.0.1:15440/evtc_tasktracker"
    echo "TASKTRACKER_DB_USER=evtc_tasktracker"
    echo "TASKTRACKER_DB_PASSWORD=$DBPASS"
    echo "TASKTRACKER_COOKIE_SECURE=false"
    echo "SERVER_PORT=8095"
  } >> "$ENVF"
  echo "app.env: parámetros de BD generados"
fi
if ! grep -q "^TASKTRACKER_USER=" "$ENVF"; then echo "Falta el propietario inicial: ejecute bootstrap-owner.sh"; exit 2; fi
set -a; . "$ENVF"; set +a

# --- Base de datos propia (contenedor aislado, volumen propio) ---
if ! docker inspect evtc-tasktracker-db >/dev/null 2>&1; then
  docker run -d --name evtc-tasktracker-db --restart unless-stopped \
    -e POSTGRES_DB=evtc_tasktracker -e POSTGRES_USER=evtc_tasktracker -e POSTGRES_PASSWORD="$TASKTRACKER_DB_PASSWORD" \
    -v evtc-tasktracker-pgdata:/var/lib/postgresql \
    -p 127.0.0.1:15440:5432 postgres:18 >/dev/null
fi
docker start evtc-tasktracker-db >/dev/null 2>&1 || true
for i in $(seq 1 30); do docker exec evtc-tasktracker-db pg_isready -U evtc_tasktracker -d evtc_tasktracker -q && break; sleep 2; done

# --- Release ---
ID="$(basename "$REL")"
DEST="$BASE/releases/$ID"
[ "$REL" = "$DEST" ] || { rm -rf "$DEST"; mkdir -p "$DEST"; cp -r "$REL/." "$DEST/"; }
PREV="$(readlink -f "$BASE/current" 2>/dev/null || true)"
ln -sfn "$DEST" "$BASE/current"

cat > "$HOME/.config/systemd/user/evtc-tasktracker.service" <<UNIT
[Unit]
Description=TaskTracker version independiente (API)
After=network.target
[Service]
EnvironmentFile=$ENVF
ExecStart=/usr/bin/java -Xmx384m -jar $BASE/current/app.jar
Restart=on-failure
RestartSec=5
UMask=0077
NoNewPrivileges=true
PrivateTmp=true
[Install]
WantedBy=default.target
UNIT

sed "s#__WWW__#$BASE/current/www#;s#listen 127.0.0.1:8096#listen $WEB_BIND:8096#" "$DEST/nginx.conf" > "$BASE/nginx.conf"
# nginx corre como el usuario de servicio (uid/gid del host) para poder leer la release (umask 077).
cat > "$BASE/nginx-main.conf" <<NGX
worker_processes 1;
error_log stderr warn;
pid /tmp/nginx.pid;
events { worker_connections 256; }
http { client_body_temp_path /tmp/cb; proxy_temp_path /tmp/pt; fastcgi_temp_path /tmp/ft; uwsgi_temp_path /tmp/ut; scgi_temp_path /tmp/st; include /etc/nginx/mime.types; access_log off; include /etc/nginx/conf.d/*.conf; }
NGX
docker rm -f evtc-tasktracker-web >/dev/null 2>&1 || true
docker run -d --name evtc-tasktracker-web --restart unless-stopped --network host --user "$(id -u):$(id -g)" \
  -v "$BASE/nginx-main.conf:/etc/nginx/nginx.conf:ro" -v "$BASE/nginx.conf:/etc/nginx/conf.d/default.conf:ro" -v "$BASE/current/www:$BASE/current/www:ro" nginx:stable-alpine >/dev/null

systemctl --user daemon-reload
systemctl --user enable evtc-tasktracker.service >/dev/null 2>&1
systemctl --user restart evtc-tasktracker.service

# --- Verificación; si falla, vuelve a la release anterior ---
for i in $(seq 1 40); do
  code="$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:8096/auth/session || true)"
  [ "$code" = "401" ] || [ "$code" = "200" ] && { echo "OK /auth/session=$code release=$ID"; exit 0; }
  sleep 3
done
echo "FALLO: la API no respondió. Log:"; journalctl --user -u evtc-tasktracker -n 40 --no-pager || true
if [ -n "$PREV" ] && [ -d "$PREV" ] && [ "$PREV" != "$DEST" ]; then ln -sfn "$PREV" "$BASE/current"; systemctl --user restart evtc-tasktracker.service; echo "Revertido a $PREV"; fi
exit 1
