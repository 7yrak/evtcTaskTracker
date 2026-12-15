# Web de TaskTracker: Angular compilado servido por Apache httpd, con proxy a la API.
# Contexto de build: raíz del repositorio.
FROM node:22-alpine AS build
WORKDIR /src
COPY front/package.json front/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY front/ ./
RUN npm run build -- --base-href=/

FROM httpd:2.4-alpine
COPY deploy/docker/web/httpd.conf /usr/local/apache2/conf/httpd.conf
COPY deploy/docker/web/tasktracker.conf /usr/local/apache2/conf/tasktracker.conf
COPY deploy/docker/web/tls.conf /usr/local/apache2/conf/tls.conf
COPY deploy/docker/web/tasktracker-site.conf /usr/local/apache2/conf/tasktracker-site.conf
COPY deploy/docker/web/entrypoint.sh /usr/local/bin/entrypoint.sh
COPY --from=build /src/dist/frontend/browser/ /usr/local/apache2/htdocs/
RUN chmod 755 /usr/local/bin/entrypoint.sh \
 && mkdir -p /tmp/httpd && chown -R daemon:daemon /tmp/httpd /usr/local/apache2/logs
# Sin privilegios: puertos altos y pid en /tmp. Con TLS_ENABLED=true se activa 8443 (certificados por volumen en /certs).
USER daemon
ENV TLS_ENABLED=false API_URL=http://api:8080
EXPOSE 8080 8443
HEALTHCHECK --interval=15s --timeout=3s --start-period=10s --retries=3 \
  CMD wget -q -O /dev/null http://127.0.0.1:8080/healthz || exit 1
ENTRYPOINT ["/usr/local/bin/entrypoint.sh"]
