# TaskTracker con Docker (Apache + API + PostgreSQL)

Despliegue con **Docker Compose**, sin Kubernetes y sin JBoss. Tres contenedores:

| Servicio | Imagen | Qué hace | Puertos |
| --- | --- | --- | --- |
| `web` | `httpd:2.4-alpine` + Angular compilado | Sirve la SPA (con fallback a `index.html`), proxy de `/api` y `/auth` a la API, cabeceras de seguridad, TLS opcional | 8080 (HTTP), 8443 (HTTPS), publicados según `.env` |
| `api` | `eclipse-temurin:21-jre-alpine` | Spring Boot, usuario no root, sistema de archivos de solo lectura | Ninguno publicado (solo red interna) |
| `db` | `postgres:18` | Base de datos con volumen `pgdata` | Ninguno publicado; red `internal` sin salida a Internet |

> **¿Por qué no JBoss?** La API es Spring Boot con Tomcat embebido: un JAR autocontenido que no necesita servidor de aplicaciones.
> Migrarla a WAR/JBoss exigiría cambiar empaquetado y dependencias sin ganar nada. Apache se usa donde sí aporta: terminación TLS,
> estáticos y proxy inverso, que es lo que hace la imagen `web`.

## Requisitos

Docker Engine 24+ con el plugin Compose v2. Acceso al registro de imágenes (ver «Registro propio» más abajo).

## Primer arranque

```bash
cp .env.example .env && chmod 600 .env
openssl rand -hex 24                 # úselo como DB_PASSWORD en .env
deploy/docker/hash-password.sh       # pide la clave del propietario y entrega la línea TASKTRACKER_PASSWORD_HASH='...'
# editar .env: DB_PASSWORD, TASKTRACKER_USER, TASKTRACKER_PASSWORD_HASH, puertos, WEB_BIND
docker compose up -d --build
docker compose ps                    # los tres servicios deben quedar «healthy»
```

La aplicación queda en `http://<WEB_BIND>:<WEB_HTTP_PORT>` (por defecto `127.0.0.1:8080`). Entre con el usuario de `.env`;
el propietario se crea **solo** si la tabla de usuarios está vacía, así que cambiar esas variables después no modifica usuarios existentes
(se administran desde la pantalla «Usuarios»).

Los secretos viven solo en `.env` (no versionado, ver `.gitignore`); ninguna imagen los contiene.

### Variables principales (`.env`)

| Variable | Uso |
| --- | --- |
| `DB_PASSWORD` | Clave de PostgreSQL (obligatoria) |
| `TASKTRACKER_USER` / `TASKTRACKER_PASSWORD_HASH` | Propietario inicial. El hash BCrypt va entre **comillas simples** (contiene `$`) |
| `WEB_BIND` | `127.0.0.1` (solo local o tras otro proxy) o `0.0.0.0` (red de la empresa) |
| `WEB_HTTP_PORT` / `WEB_HTTPS_PORT` | Puertos publicados en el host |
| `TLS_ENABLED`, `CERTS_DIR` | TLS (abajo) |
| `COOKIE_SECURE` | `true` si se accede por HTTPS (por defecto); `false` solo para pruebas por HTTP |
| `COMPOSE_PROJECT_NAME` | Prefijo de contenedores, red y volumen (permite varias instancias) |

## TLS

1. Ponga `tls.crt` (certificado + cadena intermedia) y `tls.key` en una carpeta, por ejemplo `./certs` (ignorada por git).
2. En `.env`: `TLS_ENABLED=true`, `CERTS_DIR=./certs`, `COOKIE_SECURE=true`, `WEB_BIND=0.0.0.0`.
3. `docker compose up -d`. HTTP (8080) redirige con 308 a HTTPS (8443); se envía HSTS. Para usar 80/443 del host, ponga `WEB_HTTP_PORT=80` y `WEB_HTTPS_PORT=443`
   (el contenedor corre sin privilegios, pero el mapeo del puerto lo hace Docker).

Si Evertec ya termina TLS en un Apache o balanceador corporativo, deje `TLS_ENABLED=false`, apunte ese proxy a `WEB_HTTP_PORT`
y mantenga `COOKIE_SECURE=true` (la cookie viaja solo sobre el HTTPS externo).

## Operación

```bash
docker compose logs -f api web       # logs
docker compose restart api
docker compose down                  # baja; los datos quedan en el volumen pgdata
```

**No use `docker compose down -v`**: borra el volumen con la base de datos.

### Backup y restauración de la BD

```bash
# backup (formato custom, comprimido)
docker compose exec -T db sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > backup-$(date +%F).dump

# restauración sobre una base vacía (detenga la API antes)
docker compose stop api
docker compose exec -T db sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists --no-owner' < backup-AAAA-MM-DD.dump
docker compose start api
```

Programe el backup en cron/Jenkins y guárdelo fuera del host. Pruebe la restauración periódicamente.

### Actualización

```bash
git pull
docker compose up -d --build         # reconstruye api y web; Flyway aplica las migraciones nuevas al arrancar
docker compose ps
```

Haga un backup antes de actualizar. Para volver atrás, `git checkout <tag anterior>` y repita (las migraciones de Flyway no se
deshacen: restaure el backup si una migración cambió el esquema).

## Seguridad aplicada

- Contenedores `api` y `web` sin root (uid 10001 y `daemon`), `read_only`, `cap_drop: ALL`, `no-new-privileges`.
- Solo `web` publica puertos; `db` está en una red `internal`.
- Cabeceras: CSP, `X-Frame-Options`, `nosniff`, `Referrer-Policy`, `Permissions-Policy`, HSTS con TLS; `ServerTokens Prod`.
- Cuerpo máximo de petición de 12 MB (la API acepta archivos de hasta 10 MB).
- Cookie de sesión `HttpOnly`, `SameSite=Lax`, `Secure` por defecto.

**Deuda conocida:** la CSP incluye `script-src-attr 'unsafe-inline'` porque Angular genera un `onload` en la hoja de estilos crítica.
Se elimina desactivando `optimization.styles.inlineCritical` en `front/angular.json` (no se tocó para no alterar el despliegue actual).

## Si Evertec usa Oracle u otro registro de imágenes

- **Oracle como base de datos:** hoy el esquema (Flyway `V1..V8`) y el driver son PostgreSQL. Usar Oracle implica: dependencia `ojdbc` y
  `flyway-database-oracle`, revisar los scripts SQL con sintaxis PostgreSQL, `TASKTRACKER_DB_URL=jdbc:oracle:thin:@//host:1521/servicio`, y quitar el
  servicio `db` del compose (la base la provee la empresa). Es un trabajo propio con pruebas; si PostgreSQL está permitido en la empresa, es la opción de menor riesgo.
- **Oracle Linux / imágenes base corporativas:** cambie `FROM` en `back/Dockerfile` (JRE 21) y en `deploy/docker/web/Dockerfile` (`httpd:2.4`);
  la configuración de Apache usa solo módulos estándar. Las rutas de `httpd` de otras distribuciones (`/etc/httpd`) difieren de las de la imagen oficial.
- **Registro propio (Artifactory, Harbor, OCR, etc.):** defina `API_IMAGE`, `WEB_IMAGE` e `IMAGE_TAG` en `.env`
  (p. ej. `API_IMAGE=registry.empresa.cl/tasktracker/api`), luego `docker compose build && docker compose push api web`.
  Los servidores de producción pueden usar `docker compose pull && docker compose up -d` sin compilar. Si el registro de Docker Hub está
  restringido, espeje `postgres:18`, `httpd:2.4-alpine`, `node:22-alpine`, `maven:3.9-eclipse-temurin-21` y `eclipse-temurin:21-jre-alpine`.
- **Proxy corporativo en el build:** pase `--build-arg HTTPS_PROXY=...` y agregue el certificado de la empresa a Maven/npm si inspecciona TLS.

## Relación con el despliegue actual

Este stack es **independiente** del flujo de Jenkins (`Jenkinsfile`, `deploy/deploy.sh`, nginx + systemd), que sigue intacto.
No comparten contenedores, puertos ni base de datos: use otro `COMPOSE_PROJECT_NAME` y otros puertos si corre en el mismo servidor.
