# Usuarios y roles

> Desde la migración V10 los roles son **perfiles de sistema** con permisos editables. Vigente: [`docs/perfiles-y-permisos.md`](../../docs/perfiles-y-permisos.md). Este documento describe el comportamiento original que esos perfiles reproducen.

TaskTracker (Evertec) tiene login local: usuarios en la tabla `app_users` con hash BCrypt, sesión por cookie
`HttpOnly` y CSRF en cada escritura. No usa proveedores de identidad externos.
`RoleGuardFilter` lee rol y estado del usuario **de la base en cada llamada a `/api/**`**: cambiar un rol o desactivar a
alguien surte efecto de inmediato, sin esperar a que cierre sesión.

| Rol | Puede |
|---|---|
| OWNER | Todo, incluido gestionar usuarios de cualquier rol. |
| ADMIN | Todo en los datos; gestiona usuarios MEMBER y VIEWER. |
| MEMBER | Trabajo diario: crear, editar y borrar tareas una a una, editar varias a la vez, proyectos, horas extras y recordatorios. |
| VIEWER | Solo lectura. |

Solo OWNER y ADMIN (`RoleGuardFilter.adminOnly`):

- Borrado masivo (`POST /api/tasks/bulk-delete`) y borrar todas las tareas (`DELETE /api/tasks`).
- Aplicar una carga masiva (`POST /api/tasks/import/apply`, `POST /api/overtime/import/excel`). La vista previa queda abierta.
- Borrar un proyecto (`DELETE /api/projects/{id}`).
- Cualquier cambio en Equipo (`/api/members`), incluida la carga masiva desde Excel.
- Cambiar o restaurar los colores de la interfaz (`PUT`/`DELETE /api/theme`; leer es libre).
- Todo `/api/users` (listar, crear, editar, cambiar clave, borrar).

Un rechazo por rol responde 403 con la cabecera `X-TaskTracker-Denied: role` y un `message`. La interfaz muestra el mensaje
y **no** cierra la sesión (`endsSession` en `front/src/app/core/auth.ts`). Un 401 (sesión vencida o usuario desactivado) sí.

## Reglas de gestión de usuarios (`UserAdminService`)

- Usuario: 3 a 40 caracteres (`a-z`, `0-9`, `.`, `_`, `-`), guardado en minúsculas. Contraseña: 10 a 72 bytes.
- Un ADMIN solo crea, edita, cambia la clave o borra usuarios MEMBER y VIEWER.
- Nadie cambia su propio rol, se desactiva ni se borra. Siempre queda al menos un OWNER activo.
- Cada persona cambia su propia clave con `POST /auth/password` (exige la actual). Un administrador puede fijar una nueva con
  `POST /api/users/{id}/password`.
- Freno de fuerza bruta: 5 fallos seguidos bloquean **ese usuario** 5 minutos (429), sin afectar a los demás.

## Primer arranque

Con la tabla vacía se crea el OWNER desde `TASKTRACKER_USER` y `TASKTRACKER_PASSWORD_HASH` (hash BCrypt). Con usuarios ya
creados esas variables se ignoran. Después se administra todo desde «Usuarios».

`Usuarios` (login) y `Equipo` (`/api/members`, quien recibe tareas) son listas independientes.
