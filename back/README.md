# TaskTracker — backend

API de TaskTracker (Spring Boot 3.4 / Java 21 / PostgreSQL) para Evertec, con **login local propio** (sin proveedores de identidad externos).

## Acceso

Usuarios en la tabla `app_users` (hash BCrypt) con roles OWNER, ADMIN, MEMBER y VIEWER (detalle en [`docs/roles.md`](docs/roles.md)).
Sesión por cookie `HttpOnly`, CSRF activo, y freno de fuerza bruta por usuario (5 fallos → `429` por 5 minutos).

**Primer arranque.** Con la tabla de usuarios vacía el servicio crea el propietario desde estas variables (si faltan, **no arranca**):

| Variable | Contenido |
| --- | --- |
| `TASKTRACKER_USER` | Nombre de usuario del propietario inicial |
| `TASKTRACKER_PASSWORD_HASH` | Hash BCrypt de su contraseña (nunca la contraseña en claro) |

Con usuarios ya creados se ignoran; el resto se administra desde la pantalla «Usuarios» o `/api/users`.

```bash
python3 -c "import bcrypt,sys; print(bcrypt.hashpw(sys.argv[1].encode(), bcrypt.gensalt(12)).decode())" 'tu-clave'
# o: htpasswd -bnBC 12 "" 'tu-clave' | tr -d ':\n'
```

## Base de datos

PostgreSQL. Flyway crea todo en una base **vacía** (`V1__esquema_base.sql` + `V2..V8`); una base heredada se toma como línea base V1.
Variables: `TASKTRACKER_DB_URL`, `TASKTRACKER_DB_USER`, `TASKTRACKER_DB_PASSWORD`, `TASKTRACKER_FLYWAY` (por defecto `true`),
`TASKTRACKER_DDL_AUTO` (por defecto `validate`) y `TASKTRACKER_COOKIE_SECURE` (por defecto `true`; `false` solo para desarrollo en http).

## Endpoints de sesión

`GET /auth/csrf`, `POST /auth/login` (form `username`/`password` + cabecera CSRF), `GET /auth/session` (usuario, nombre y rol),
`POST /auth/password` (cambiar la propia clave), `POST /auth/logout`. Administración: `/api/users` (OWNER/ADMIN).

## Desarrollo

```bash
mvn -B -ntp package   # compila y corre las pruebas (H2 en memoria)
mvn spring-boot:run   # puerto 8081, solo 127.0.0.1
```
