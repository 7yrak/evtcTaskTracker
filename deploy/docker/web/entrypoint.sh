#!/bin/sh
# Genera la parte dinámica de la configuración según el entorno y arranca httpd en primer plano.
set -eu
mkdir -p /tmp/httpd
OUT=/tmp/httpd/dynamic.conf
{
  echo "Define API_URL ${API_URL:-http://api:8080}"
  if [ "${TLS_ENABLED:-false}" = "true" ]; then
    [ -r /certs/tls.crt ] && [ -r /certs/tls.key ] || { echo "TLS_ENABLED=true pero faltan /certs/tls.crt y /certs/tls.key" >&2; exit 1; }
    echo "Define TLS_ON 1"
    # Puerto público HTTPS para la redirección desde HTTP (sin sufijo si es 443)
    if [ "${PUBLIC_HTTPS_PORT:-8443}" = "443" ]; then echo 'Define HTTPS_PORT_SUFFIX ""'; else echo "Define HTTPS_PORT_SUFFIX :${PUBLIC_HTTPS_PORT:-8443}"; fi
  fi
} > "$OUT"
exec httpd -DFOREGROUND
