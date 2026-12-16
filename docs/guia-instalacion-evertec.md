# TaskTracker — Guía de instalación

**Versión corporativa para Evertec · Despliegue con Docker Compose**

| | |
| --- | --- |
| Audiencia | Equipos de Infraestructura, Arquitectura y Seguridad |
| Alcance | Instalación, verificación, primer uso, operación, actualización y hardening |
| Tecnología | Docker Engine + Compose v2 (sin Kubernetes, sin JBoss) |
| Idioma de la aplicación | Español |

**Convención de estado.** Cada procedimiento indica si fue ejecutado realmente en un entorno Docker aislado:

- ✅ **Probado**: ejecutado de punta a punta en un entorno de laboratorio (detalle en el Anexo A).
- ⚠️ **No probado**: se entrega como referencia técnica, pero no se pudo ejecutar en el laboratorio; debe validarse en el ambiente de Evertec antes de producción.

Los valores entre `<...>` (hosts, rutas, registro de imágenes, dominios) son marcadores: reemplácelos por los de su ambiente.

---

## 1. Resumen de la solución

TaskTracker se compone de tres contenedores:

| Servicio | Imagen base | Función | Exposición |
| --- | --- | --- | --- |
| `web` | `httpd:2.4-alpine` (Apache) | Sirve la aplicación Angular, hace proxy inverso de `/api` y `/auth` a la API, aplica cabeceras de seguridad y, opcionalmente, TLS | Puertos 8080 (HTTP) y 8443 (HTTPS), configurables |
| `api` | `eclipse-temurin:21-jre-alpine` | API Spring Boot (Java 21, Tomcat embebido), sesión por cookie, roles y migraciones Flyway | Ninguna: solo red interna |
| `db` | `postgres:18` | Base de datos PostgreSQL con volumen persistente `pgdata` | Ninguna; red interna sin salida a Internet |

Diagramas de componentes y de despliegue: carpeta `docs/arquitectura/` del repositorio.

**Por qué Apache y no JBoss.** La API es Spring Boot con Tomcat embebido: un JAR autocontenido que no requiere servidor de aplicaciones. Pasarla a WAR/JBoss obligaría a cambiar empaquetado y dependencias, y a mantener un servidor adicional, sin beneficio funcional. Apache se usa donde sí aporta valor: terminación TLS, archivos estáticos y proxy inverso. Si Evertec exige un Apache corporativo propio al frente, ver la sección 5.4.

---

## 2. Requisitos

### 2.1 Servidor

| Recurso | Mínimo | Recomendado | Observación |
| --- | --- | --- | --- |
| CPU | 2 vCPU | 4 vCPU | |
| Memoria | 2 GB | 4 GB | En laboratorio, en reposo: API ≈ 280 MB, PostgreSQL ≈ 50 MB, Apache ≈ 7 MB |
| Disco | 10 GB | 20 GB + espacio para respaldos | Las imágenes ocupan ≈ 330 MB comprimidas; compilar en el servidor necesita varios GB temporales (Maven, npm) |
| Sistema operativo | Linux x86_64 con Docker | RHEL/Oracle Linux/Ubuntu LTS | ⚠️ Probado solo sobre Linux con Docker Engine 29 |

### 2.2 Software

| Componente | Versión | Verificación |
| --- | --- | --- |
| Docker Engine | 24 o superior | `docker --version` |
| Docker Compose (plugin v2) | 2.24 o superior (necesario para el override de BD externa) | `docker compose version` |
| `git` | cualquiera | solo si se obtiene el código por Git |
| `openssl`, `curl` | cualquiera | generación de claves/certificados y pruebas |

Java, Maven y Node.js **no** se instalan en el servidor: se usan dentro de las imágenes de compilación. Java 21 solo sería necesario en una instalación sin Docker, que no es el modo soportado aquí.

### 2.3 Red y puertos

| Sentido | Destino | Puerto | Para qué |
| --- | --- | --- | --- |
| Entrada | Servidor TaskTracker | `WEB_HTTP_PORT` (def. 8080) | HTTP; con TLS solo redirige a HTTPS |
| Entrada | Servidor TaskTracker | `WEB_HTTPS_PORT` (def. 8443) | HTTPS (si `TLS_ENABLED=true`). Puede usarse 80/443 |
| Salida (solo al compilar) | Registro de imágenes, repositorios Maven y npm | 443 | Ver 2.4 |

PostgreSQL (5432) y la API (8080 interno) **no se publican** fuera de Docker.

### 2.4 Acceso a imágenes y dependencias: tres modalidades

| Modalidad | Cuándo usarla | Qué necesita |
| --- | --- | --- |
| **A. Compilar en el servidor** | Servidor con salida a Internet o a espejos corporativos | Acceso a Docker Hub (o espejo) para `postgres:18`, `httpd:2.4-alpine`, `node:22-alpine`, `maven:3.9-eclipse-temurin-21`, `eclipse-temurin:21-jre-alpine`; a Maven Central y al registro npm |
| **B. Registro interno** | Recomendada para producción | Un equipo con acceso compila y publica en el registro corporativo; el servidor solo hace `pull` (sección 3.3) |
| **C. Instalación offline** | Servidor sin salida alguna | Archivo `.tar` generado con `docker save` y cargado con `docker load` (sección 3.4) |

---

## 3. Obtención del paquete

### 3.1 Contenido

El repositorio contiene todo lo necesario: `docker-compose.yml`, `.env.example`, `back/` (API y su `Dockerfile`), `front/` (Angular), `deploy/docker/` (imagen y configuración de Apache, script de hash de clave) y `docs/`.

### 3.2 Modalidad A — Compilar en el servidor ✅

```bash
git clone <url-del-repositorio> tasktracker && cd tasktracker
git checkout <tag-o-rama-de-la-version>      # p. ej. un tag de release
```

Si recibe el código como `.zip`/`.tar.gz`, descomprímalo y entre a la carpeta; no se necesita Git.

### 3.3 Modalidad B — Registro interno ⚠️

En un equipo con acceso al código y a Internet:

```bash
# En .env defina las imágenes de su registro:
#   API_IMAGE=<registro>/tasktracker/api
#   WEB_IMAGE=<registro>/tasktracker/web
#   IMAGE_TAG=1.0.0
docker login <registro>
docker compose build
docker compose push api web
```

En el servidor de destino, con el mismo `.env`:

```bash
docker compose pull && docker compose up -d --no-build
```

> Espeje también `postgres:18` en su registro y use esa ruta en `docker-compose.yml` si el servidor no puede llegar a Docker Hub. `--no-build` evita que Compose intente compilar.

### 3.4 Modalidad C — Instalación offline (`docker save` / `docker load`) ✅

El export, la carga y el arranque con `--no-build` se probaron borrando antes las imágenes locales.

**En un equipo con Internet** (compilar y exportar):

```bash
docker compose build
docker tag tasktracker-api:latest tasktracker-api:1.0.0
docker tag tasktracker-web:latest tasktracker-web:1.0.0
docker save -o tasktracker-images-1.0.0.tar \
    tasktracker-api:1.0.0 tasktracker-web:1.0.0 postgres:18
sha256sum tasktracker-images-1.0.0.tar > tasktracker-images-1.0.0.tar.sha256
```

El `.tar` pesa ≈ 330 MB. Transfiéralo junto con el repositorio (o solo `docker-compose.yml` y `.env.example`) por el canal autorizado.

**En el servidor sin Internet**:

```bash
sha256sum -c tasktracker-images-1.0.0.tar.sha256
docker load -i tasktracker-images-1.0.0.tar
# en .env:  IMAGE_TAG=1.0.0
docker compose up -d --no-build
```

---

## 4. Configuración

### 4.1 Archivo `.env` ✅

```bash
cp .env.example .env
chmod 600 .env          # contiene secretos; no se versiona (.gitignore)
```

| Variable | Obligatoria | Descripción |
| --- | --- | --- |
| `COMPOSE_PROJECT_NAME` | No | Prefijo de contenedores, red y volumen (permite varias instancias). Def.: `tasktracker` |
| `DB_NAME`, `DB_USER` | No | Base y usuario de PostgreSQL. Def.: `tasktracker` |
| `DB_PASSWORD` | **Sí** | Clave de PostgreSQL. Compose no arranca sin ella |
| `TASKTRACKER_USER` | **Sí** | Usuario del propietario inicial (3–40 caracteres: letras, números, punto, guion) |
| `TASKTRACKER_PASSWORD_HASH` | **Sí** | Hash BCrypt de la clave del propietario inicial, **entre comillas simples** |
| `WEB_BIND` | No | `127.0.0.1` (solo local o tras otro proxy) o `0.0.0.0` (toda la red). Def.: `127.0.0.1` |
| `WEB_HTTP_PORT`, `WEB_HTTPS_PORT` | No | Puertos publicados en el host. Def.: 8080 y 8443 |
| `TLS_ENABLED`, `CERTS_DIR` | No | TLS en Apache (4.4). Def.: `false`, `./certs` |
| `COOKIE_SECURE` | No | `true` si el acceso es por HTTPS (def.); `false` solo para pruebas por HTTP |
| `API_IMAGE`, `WEB_IMAGE`, `IMAGE_TAG` | No | Nombres y versión de las imágenes (modalidades B y C) |

### 4.2 Secretos ✅

```bash
openssl rand -hex 24          # úselo como DB_PASSWORD
```

Reglas: use un gestor de secretos o una bóveda corporativa para guardar estos valores; no los envíe por correo ni los pegue en tickets; `.env` debe tener permiso `600` y pertenecer al usuario que opera Docker.

### 4.3 Clave inicial del propietario (OWNER) con hash BCrypt ✅

La aplicación nunca recibe la clave en texto plano: solo el hash. El script usa `htpasswd` desde la imagen `httpd` (no instala nada en el servidor):

```bash
deploy/docker/hash-password.sh
# Pide la clave dos veces (sin eco) y entrega:
# TASKTRACKER_PASSWORD_HASH='$2y$12$....'
```

Copie esa línea completa a `.env` (con las comillas simples) y defina `TASKTRACKER_USER`. Si el servidor no tiene la imagen `httpd:2.4-alpine`, cárguela antes (sección 3.4) o genere el hash en otro equipo con `htpasswd -niBC 12 ''`.

Puntos a tener presente:

- La clave debe tener **al menos 10 caracteres**.
- Estas variables se usan **solo si la tabla de usuarios está vacía** (primer arranque). Cambiarlas después no modifica a los usuarios existentes; las claves se cambian desde la aplicación.
- El hash puede borrarse de `.env` una vez creado el propietario, o mantenerse protegido (no representa la clave).

### 4.4 Certificados TLS en Apache ✅

1. Reúna en una carpeta (p. ej. `./certs`) dos archivos con **esos nombres exactos**: `tls.crt` (certificado del servidor **más** cadena intermedia, en PEM) y `tls.key` (clave privada, PEM sin contraseña).
2. **Permisos de la clave.** Apache corre sin privilegios dentro del contenedor, con el usuario `daemon` (uid 2). Si `tls.key` es `600` de `root`, el contenedor `web` **no arranca** (se reinicia en bucle con el mensaje «faltan /certs/tls.crt y /certs/tls.key»). Opciones:

   ```bash
   # Opción recomendada: dejar la clave como propiedad del uid del contenedor
   sudo chown 2:2 certs/tls.key && sudo chmod 600 certs/tls.key
   # Alternativa: lectura para todos en el host (solo si el host es de uso dedicado)
   chmod 644 certs/tls.key
   ```

3. En `.env`:

   ```ini
   TLS_ENABLED=true
   CERTS_DIR=./certs
   COOKIE_SECURE=true
   WEB_BIND=0.0.0.0
   # Para usar 80/443 del host:
   # WEB_HTTP_PORT=80
   # WEB_HTTPS_PORT=443
   ```

4. Aplique con `docker compose up -d`. HTTP responde `308` redirigiendo a HTTPS y se envía HSTS. Se aceptan solo TLS 1.2 y 1.3 con suites AEAD.

Prueba de laboratorio con certificado autofirmado (✅):

```bash
openssl req -x509 -newkey rsa:2048 -nodes -days 365 \
  -subj "/CN=<nombre-dns>" -addext "subjectAltName=DNS:<nombre-dns>" \
  -keyout certs/tls.key -out certs/tls.crt
```

> Para producción use un certificado emitido por la CA corporativa. La renovación se hace reemplazando los archivos y ejecutando `docker compose restart web` (⚠️ no probado el ciclo de renovación en sí; el reinicio sí).

---

## 5. Arranque

### 5.1 Primer arranque ✅

```bash
docker compose up -d --build        # modalidad A (compila)
# o:  docker compose up -d --no-build   # modalidades B y C
docker compose ps
```

La compilación inicial tardó unos 3 minutos en el laboratorio (descarga de dependencias incluida; depende de la red y la CPU). Los tres servicios deben quedar en estado **`healthy`**. Al primer arranque Flyway crea el esquema (migraciones V1 a V9) y la API crea el propietario.

### 5.2 Orden de arranque

`db` (healthcheck con `pg_isready`) → `api` (healthcheck de puerto 8080) → `web` (healthcheck `GET /healthz`). Compose espera a cada dependencia sana antes de continuar. Todos los servicios tienen `restart: unless-stopped`: vuelven solos tras reiniciar Docker o el servidor (⚠️ el reinicio del servidor completo no se probó; el reinicio de contenedores sí).

### 5.3 Comandos de operación diaria ✅

```bash
docker compose ps                    # estado y salud
docker compose logs -f api web       # logs en vivo (Ctrl+C para salir)
docker compose logs --tail 100 db
docker compose restart api
docker compose down                  # detiene y elimina contenedores; los datos quedan en el volumen
```

> ⛔ **Nunca ejecute `docker compose down -v`** ni `docker volume rm`: borran la base de datos.

### 5.4 Si Evertec ya tiene un Apache o balanceador corporativo al frente ⚠️

Deje `TLS_ENABLED=false`, publique el contenedor solo a localhost (`WEB_BIND=127.0.0.1`) y apunte su proxy a `WEB_HTTP_PORT`. Mantenga `COOKIE_SECURE=true`: la cookie solo viaja por el HTTPS externo. Ejemplo de referencia para el Apache corporativo (requiere `mod_proxy`, `mod_proxy_http`, `mod_ssl`, `mod_headers`):

```apache
<VirtualHost *:443>
    ServerName <nombre-dns>
    SSLEngine on
    SSLCertificateFile    <ruta>/servidor.crt
    SSLCertificateKeyFile <ruta>/servidor.key
    SSLCertificateChainFile <ruta>/cadena.crt

    ProxyPreserveHost On
    RequestHeader set X-Forwarded-Proto "https"
    ProxyPass        / http://127.0.0.1:<WEB_HTTP_PORT>/
    ProxyPassReverse / http://127.0.0.1:<WEB_HTTP_PORT>/
    LimitRequestBody 12582912
</VirtualHost>
```

Este bloque **no fue probado**; valide sesión, login y carga de archivos (hasta 10 MB) tras configurarlo.

---

## 6. Verificación

Reemplace `<url>` por `http://127.0.0.1:<WEB_HTTP_PORT>` (o `https://<nombre-dns>`; con certificado interno añada `--cacert <ca.crt>`). Todos estos pasos ✅.

| # | Prueba | Comando | Resultado esperado |
| --- | --- | --- | --- |
| 1 | Contenedores sanos | `docker compose ps` | `db`, `api`, `web` en `(healthy)` |
| 2 | Sondeo de salud | `curl -s -o /dev/null -w "%{http_code}\n" <url>/healthz` | `200` |
| 3 | Aplicación | `curl -s -o /dev/null -w "%{http_code}\n" <url>/` | `200` |
| 4 | API protegida | `curl -s -o /dev/null -w "%{http_code}\n" <url>/api/members` | `401` |
| 5 | Migraciones | `docker compose exec -T db psql -U tasktracker -d tasktracker -c "select version,success from flyway_schema_history"` | Versiones 1 a 9, `success = t` |
| 6 | Propietario creado | `docker compose exec -T db psql -U tasktracker -d tasktracker -c "select username,role from app_users"` | Fila con su usuario y rol `OWNER` |
| 7 | HTTP→HTTPS (con TLS) | `curl -sI http://<host>:<WEB_HTTP_PORT>/ \| head -1` | `308` con `Location: https://...` |
| 8 | Cabeceras (con TLS) | `curl -skI https://<host>:<WEB_HTTPS_PORT>/` | `Strict-Transport-Security`, `X-Frame-Options: DENY`, `Content-Security-Policy` |

Si cambió `DB_USER`/`DB_NAME`, úselos en los comandos 5 y 6.

**Prueba de inicio de sesión por línea de comandos** (la aplicación usa cookie de sesión y token CSRF):

```bash
JAR=/tmp/tt.cookies; URL=<url>
TOKEN=$(curl -s -c $JAR -b $JAR $URL/auth/csrf | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')
# Clave incorrecta -> 401 ; correcta -> 204
curl -s -c $JAR -b $JAR -o /dev/null -w "%{http_code}\n" -H "X-CSRF-TOKEN: $TOKEN" \
     -d "username=<usuario>" --data-urlencode "password=<clave>" $URL/auth/login
curl -s -b $JAR $URL/auth/session       # {"role":"OWNER","username":"..."}
rm -f $JAR
```

Tras 5 intentos fallidos seguidos, ese usuario recibe `429` durante 5 minutos (protección contra fuerza bruta; el estado vive en memoria y se reinicia al reiniciar la API).

Verificación visual: abra `<url>` en el navegador, inicie sesión y confirme que carga el panel.

---

## 7. Primer uso

### 7.1 Cambio de clave del propietario ✅ (API) / ⚠️ (pantalla)

Ingrese con el propietario y cambie la clave desde el menú de usuario (**Cambiar contraseña**). El endpoint equivalente (`POST /auth/password`) se probó y responde `204`. La clave nueva debe tener al menos 10 caracteres.

### 7.2 Usuarios y roles ✅

En el menú **Usuarios** (visible solo para OWNER y ADMIN) cree las cuentas (**Nuevo usuario**). Roles:

| Rol | Puede |
| --- | --- |
| `OWNER` | Todo, incluida la gestión de usuarios de cualquier rol. Siempre debe existir al menos un OWNER activo |
| `ADMIN` | Todo salvo gestionar OWNER y ADMIN: administra usuarios `MEMBER` y `VIEWER`, equipo, apariencia y operaciones masivas |
| `MEMBER` | Trabajo diario: crear/editar/borrar tareas y proyectos individualmente. No puede administrar equipo, usuarios, tema ni operaciones masivas (recibe `403`) |
| `VIEWER` | Solo lectura |

Se verificó con un usuario `MEMBER`: puede iniciar sesión y cambiar su clave, y la API le responde `403` en operaciones de administración.

Recomendaciones: cree un segundo OWNER nominal como respaldo, use cuentas nominales (no compartidas) y entregue claves temporales que cada persona cambie en su primer ingreso (⚠️ la aplicación aún no obliga a cambiarla).

### 7.3 Carga del equipo por Excel ✅ (plantilla) / ⚠️ (carga completa)

En **Equipo** → **Cargar desde Excel**: descargue la plantilla, complete **Nombre** y **Correo** (obligatorios) y **Rol** (opcional), súbala y revise la **previsualización por fila** antes de confirmar. Reglas: máximo 300 filas, solo `.xlsx`, el correo identifica a la persona (si ya existe se omite, nunca se modifica), por defecto «todo o nada» (con una casilla para cargar solo las filas válidas). La descarga de la plantilla se probó; la subida con el archivo se valida en la pantalla. Detalle en `docs/colores-y-carga-de-equipo.md`.

### 7.4 Colores y marca ⚠️

- **Colores:** **Configuración › Apariencia › Colores y marca** (OWNER/ADMIN). Cada color se verifica y ajusta automáticamente para cumplir contraste de accesibilidad; se puede restaurar a los valores de fábrica.
- **Logo y nombre de la empresa:** se definen en el código, en `front/src/app/core/branding.ts` (`logoUrl`: copie el logo oficial a `front/public/` y apunte a él). Requiere recompilar la imagen `web` (`docker compose build web && docker compose up -d`). El repositorio no incluye logos oficiales de Evertec.

---

## 8. Respaldo y restauración de PostgreSQL

Los datos viven en el volumen Docker `pgdata`. Haga respaldo **antes de cada actualización** y de forma programada.

### 8.1 Respaldo ✅

```bash
docker compose exec -T db sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' \
    > backup-$(date +%F).dump
ls -l backup-*.dump        # no debe quedar en 0 bytes
```

Ejemplo de tarea diaria (⚠️ programación en cron no probada; el comando sí):

```bash
# /etc/cron.d/tasktracker-backup  (ajuste rutas y usuario)
30 2 * * * <usuario> cd <ruta>/tasktracker && \
  docker compose exec -T db sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' \
  > <ruta-respaldos>/tt-$(date +\%F).dump && find <ruta-respaldos> -name 'tt-*.dump' -mtime +14 -delete
```

Guarde además, de forma cifrada y fuera del host: `.env` y la carpeta de certificados. Copie los respaldos a otro servidor o almacenamiento.

### 8.2 Restauración ✅

Probada eliminando datos, restaurando y verificando que volvieron.

```bash
docker compose stop api
docker compose exec -T db sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists --no-owner' \
    < backup-AAAA-MM-DD.dump
docker compose start api
docker compose ps                     # api vuelve a «healthy»
```

Pruebe la restauración en un ambiente aparte al menos una vez por trimestre.

### 8.3 Persistencia ✅

Reiniciar `db`, `api` o `web`, o ejecutar `docker compose down` y luego `up -d`, conserva los datos (volumen `pgdata`).

---

## 9. Actualización y rollback

### 9.1 Actualización ✅

```bash
# 1) Respaldo (sección 8.1)
# 2a) Con código fuente (modalidad A)
git fetch --tags && git checkout <tag-nuevo>
docker compose up -d --build
# 2b) Con registro o archivo .tar (modalidades B/C): cambie IMAGE_TAG en .env y
docker compose pull && docker compose up -d --no-build     # B
docker load -i tasktracker-images-<nueva>.tar && docker compose up -d --no-build   # C
# 3) Verificar
docker compose ps && curl -s -o /dev/null -w "%{http_code}\n" <url>/healthz
```

Flyway aplica automáticamente las migraciones pendientes al arrancar la API. Las migraciones del proyecto son aditivas.

### 9.2 Rollback ✅ (cambio de versión de imágenes)

```bash
# en .env:  IMAGE_TAG=<version-anterior>      (la imagen anterior debe seguir en el host o registro)
docker compose up -d --no-build
```

Se probó el paso 1.0.0 → 1.0.1 → 1.0.0 con recreación de `api` y `web` y datos intactos. **Las migraciones de base de datos no se deshacen solas**: si la versión nueva aplicó una migración y debe volver atrás, restaure el respaldo previo (8.2) junto con la imagen anterior (⚠️ este escenario combinado no se probó con una migración real).

Conserve siempre la versión anterior de las imágenes (`docker images`) hasta confirmar la nueva.

---

## 10. Solución de problemas

| Síntoma | Causa probable | Qué hacer |
| --- | --- | --- |
| `required variable ... is missing a value` al ejecutar `docker compose` | Falta `DB_PASSWORD`, `TASKTRACKER_USER` o `TASKTRACKER_PASSWORD_HASH` | Complete `.env`. (✅ probado) |
| `web` se reinicia: «TLS_ENABLED=true pero faltan /certs/tls.crt y /certs/tls.key» | Archivos ausentes, con otro nombre o clave ilegible para el uid 2 | Revise nombres y permisos (4.4). (✅ reproducido y corregido) |
| `api` sale con «No hay usuarios. Configura TASKTRACKER_USER…» | Hash vacío o inválido en una base nueva | Regenere el hash (4.3); verifique las comillas simples y que no haya `$` expandidos |
| Hash BCrypt mal interpretado | `.env` sin comillas simples | Use `TASKTRACKER_PASSWORD_HASH='$2y$...'` |
| Login devuelve `429` | 5 fallos seguidos | Esperar 5 minutos o reiniciar `api` |
| Login correcto pero la sesión no se mantiene en HTTP | `COOKIE_SECURE=true` con acceso por HTTP | Acceda por HTTPS (recomendado) o use `COOKIE_SECURE=false` solo en pruebas |
| `403` en una acción | El rol no la permite | Revise el rol en **Usuarios** |
| Error 413 / subida rechazada | Archivo > 10 MB (límite de la API; Apache admite 12 MB) | Reduzca el archivo |
| Puerto ocupado al arrancar | Otro servicio usa `WEB_HTTP_PORT`/`WEB_HTTPS_PORT` | Cambie los puertos en `.env` |
| Fallos de descarga al compilar | Sin salida a Internet o proxy con inspección TLS | Use modalidad B/C, o pase `--build-arg HTTPS_PROXY=...` e instale la CA corporativa en Maven/npm (⚠️ no probado en su red) |
| `docker pull` limitado (429) | Límite de Docker Hub | Use un espejo o registro interno |
| `api` no llega a «healthy» | Base no disponible o migración fallida | `docker compose logs api` y `docker compose logs db` |

Recolección de información para soporte:

```bash
docker compose ps
docker compose logs --tail 200 api web db
docker version && docker compose version
```

No incluya `.env` ni claves en los reportes.

---

## 11. Seguridad

### 11.1 Medidas ya aplicadas por la solución

- Contenedores `api` y `web` sin root, con sistema de archivos de solo lectura, `cap_drop: ALL` y `no-new-privileges`.
- Solo `web` publica puertos; `db` y `api` quedan en red interna. La red de la base de datos es `internal` (sin salida a Internet).
- Apache: `ServerTokens Prod`, `TraceEnable Off`, CSP, `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy`, `Permissions-Policy`, HSTS con TLS, TLS 1.2/1.3.
- Sesión por cookie `HttpOnly`, `SameSite=Lax`, `Secure` por defecto, expira a las 8 horas, protección CSRF.
- Claves de usuarios con BCrypt; freno de fuerza bruta por usuario; control de acceso por rol en cada llamada a la API.
- Los secretos solo llegan por variables de entorno; ninguna imagen los contiene.

### 11.2 Hardening recomendado en el servidor (⚠️ no probado)

- Firewall del host: permitir entrada solo a `WEB_HTTP_PORT`/`WEB_HTTPS_PORT` desde las redes que correspondan; `WEB_BIND=127.0.0.1` si hay otro proxy delante. Nota: Docker publica puertos saltándose algunas reglas de `ufw`/`firewalld`; valide con un escaneo desde otra máquina.
- Usuario de sistema dedicado para operar la solución; `.env` `600`, certificados `600`.
- Rotación de logs de Docker (por defecto crecen sin límite). En `/etc/docker/daemon.json`:
  `{"log-driver":"json-file","log-opts":{"max-size":"10m","max-file":"5"}}` y reinicio del demonio.
- Envío de logs a su plataforma de monitoreo (los contenedores escriben a salida estándar).
- Escaneo periódico de imágenes con la herramienta corporativa y reconstrucción mensual para recibir parches de las imágenes base.
- Actualizaciones del sistema operativo y de Docker según su ciclo de parches.
- Monitoreo del endpoint `/healthz` y del estado de los contenedores.

### 11.3 Rotación de secretos (⚠️ no probada)

| Secreto | Procedimiento |
| --- | --- |
| Clave de un usuario | Desde la aplicación (Usuarios o Cambiar contraseña) |
| `DB_PASSWORD` | 1) Respaldo. 2) `docker compose exec -T db sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "ALTER USER <usuario> PASSWORD '"'"'<nueva>'"'"'"'`. 3) Actualice `.env`. 4) `docker compose up -d` (recrea `api`). La variable `POSTGRES_PASSWORD` solo se aplica al crear el volumen: cambiarla en `.env` no modifica la clave ya guardada en PostgreSQL |
| Certificado TLS | Reemplace `tls.crt`/`tls.key` y ejecute `docker compose restart web` |
| Propietario inicial | `TASKTRACKER_PASSWORD_HASH` no afecta a usuarios existentes; cambie su clave desde la aplicación |

### 11.4 Deuda de seguridad conocida

- La CSP incluye `script-src-attr 'unsafe-inline'` por un `onload` que genera Angular en la hoja de estilos crítica. Se elimina desactivando `optimization.styles.inlineCritical` en `front/angular.json`; no se hizo para no alterar el comportamiento actual.
- No hay obligación de cambio de clave en el primer ingreso ni autenticación multifactor ni integración con directorio corporativo (LDAP/SSO). Si Evertec lo requiere, es una extensión a planificar.

---

## 12. Alternativas de infraestructura

### 12.1 PostgreSQL existente en lugar del contenedor `db` ✅

Si Evertec ya opera PostgreSQL (versión 14 o superior recomendada; la solución se probó con la 18), cree antes una base y un usuario propietario del esquema (la API ejecuta migraciones Flyway con ese usuario). Luego use el archivo ya incluido `deploy/docker/docker-compose.bd-externa.yml`:

```ini
# .env (además de las variables habituales; DB_PASSWORD puede quedar con cualquier valor)
EXTERNAL_DB_URL=jdbc:postgresql://<host-bd>:5432/<base>
EXTERNAL_DB_USER=<usuario>
EXTERNAL_DB_PASSWORD=<clave>
```

```bash
docker compose -f docker-compose.yml -f deploy/docker/docker-compose.bd-externa.yml up -d --build
```

El contenedor `db` no se levanta y la API se conecta a la base externa. La API debe poder alcanzar el host y puerto de PostgreSQL desde la red `frontend` (la que tiene salida). Las migraciones se aplicaron correctamente sobre una base nueva en una instancia PostgreSQL separada (laboratorio). Con una base gestionada externamente, el respaldo (sección 8) pasa a ser responsabilidad de quien la administra (`pg_dump` contra ese servidor). Si el usuario de la API no puede crear tablas, desactive Flyway con `TASKTRACKER_FLYWAY=false` y aplique usted mismo los scripts `back/src/main/resources/db/migration/V*.sql` en orden. ⚠️ Esa variante no se probó.

### 12.2 Oracle como base de datos ⚠️ no soportada hoy

El esquema (scripts Flyway V1–V9) y el driver son de PostgreSQL. Usar Oracle requiere trabajo de desarrollo con pruebas: dependencias `ojdbc` y `flyway-database-oracle`, adaptar los scripts SQL con sintaxis PostgreSQL, cambiar el dialecto de Hibernate y `TASKTRACKER_DB_URL=jdbc:oracle:thin:@//<host>:1521/<servicio>`. Si PostgreSQL está permitido en Evertec (contenedor o instancia existente), es la opción de menor riesgo.

### 12.3 JBoss / WildFly

No se usa ni se necesita (ver sección 1). Si una política obliga a ejecutar en JBoss, habría que reempaquetar la API como WAR, adaptar sesión y configuración y revalidar seguridad: es un proyecto aparte, sin beneficio funcional.

### 12.4 Imágenes base corporativas

Cambie la línea `FROM` en `back/Dockerfile` (JRE 21) y en `deploy/docker/web/Dockerfile` (`httpd:2.4`). La configuración de Apache usa módulos estándar, pero las rutas de otras distribuciones (`/etc/httpd`) difieren de las de la imagen oficial. ⚠️ No probado.

### 12.5 Sin Docker, o con Podman / Kubernetes ⚠️

No es el modo soportado. El stack se diseñó para Docker Compose. Podman con `podman-compose` y Docker rootless no se probaron; la API puede ejecutarse con `java -jar` (Java 21) y la web servirse con cualquier Apache o nginx, pero eso exige reproducir la configuración de proxy y seguridad a mano.

---

## 13. Desinstalación

```bash
docker compose down            # conserva los datos
# SOLO si desea borrar TODO, incluida la base de datos (irreversible; haga respaldo antes):
docker compose down -v --rmi local
```

---

## Anexo A — Registro de validación

Entorno de laboratorio aislado: Docker Engine 29.9 y Compose 5.7 sobre Linux, proyecto Compose y puertos distintos a los por defecto, todo eliminado al terminar. Código de `main` al 16/12/2026.

| Prueba | Resultado |
| --- | --- |
| Compilación de `api` y `web` con Docker Compose | ✅ |
| Generación del hash BCrypt con `hash-password.sh` | ✅ |
| Arranque de `db`, `api` y `web`, los tres `healthy` | ✅ |
| Migraciones Flyway V1–V9 y creación del propietario | ✅ |
| `/healthz` 200, `/` 200, `/api/*` sin sesión 401 | ✅ |
| Login incorrecto 401 / correcto 204, sesión con rol `OWNER` | ✅ |
| Creación de usuario `MEMBER` por API; `MEMBER` recibe 403 en administración | ✅ |
| Cambio de clave propia (`/auth/password`) | ✅ |
| Descarga de plantilla Excel del equipo | ✅ |
| Respaldo `pg_dump` y restauración `pg_restore` (datos recuperados) | ✅ |
| Persistencia tras reiniciar contenedores | ✅ |
| TLS con certificado autofirmado: 308 de HTTP a HTTPS, HSTS y cabeceras, login con cookie `Secure` | ✅ |
| Fallo con clave privada ilegible (`600` de root) y solución con `chown 2:2` | ✅ |
| `docker save` / `docker load` y arranque con `--no-build` sin imágenes previas | ✅ |
| Cambio de `IMAGE_TAG` 1.0.0 → 1.0.1 → 1.0.0 (actualización y rollback de imágenes) | ✅ |
| Error claro al faltar variables obligatorias | ✅ |
| PostgreSQL externo mediante `docker-compose.bd-externa.yml` | ✅ |
| Pantallas de la interfaz (menús, previsualización de Excel, Apariencia) | ⚠️ no recorridas en navegador en esta validación |
| Registro interno (push/pull), proxy corporativo, Apache corporativo delante | ⚠️ no probado |
| Reinicio del servidor completo, SELinux, Docker rootless, Podman | ⚠️ no probado |
| Rotación de `DB_PASSWORD`, renovación de certificado, cron de respaldo | ⚠️ no probado |
| Oracle, JBoss | ⚠️ no soportado / no aplica |
