# Perfiles y permisos

Reemplaza el rol fijo de cada usuario por un **perfil** con permisos por módulo y acción. Los cuatro roles de antes
(OWNER, ADMIN, MEMBER, VIEWER) siguen existiendo como **perfiles de sistema** con exactamente los permisos que tenían.
Pantalla: menú **Perfiles** (`/perfiles`). El perfil se elige al crear o editar un usuario (**Usuarios**).

## Modelo

- `app_profiles` (código estable, nombre, descripción, `is_system`) y `app_profile_permissions` (perfil, permiso).
- `app_users.profile_id` (obligatorio) reemplaza a `app_users.role`. La columna `role` se **conserva sin uso y ahora
  opcional** para poder volver a la versión anterior; se puede borrar en una migración futura.
- El catálogo de permisos es cerrado y vive en código (`Permission`): 41 permisos `MÓDULO_ACCIÓN`.

| Módulo | Acciones |
|---|---|
| Tareas | ver, crear, editar, eliminar, acciones masivas, cargar Excel |
| Proyectos | ver, crear, editar, eliminar |
| Horas extras | ver, crear, editar, eliminar, cargar Excel |
| Recordatorios | ver, crear, editar, eliminar |
| Incidentes productivos | ver, editar, eliminar, acciones masivas, cargar Excel |
| Capacidad | ver, editar |
| Equipo | ver, crear, editar, eliminar, cargar Excel |
| Mantenedores | editar (leer los catálogos es libre: alimentan los formularios) |
| Configuración (colores) | editar (leer el tema es libre) |
| Usuarios | ver, crear, editar (incluye cambiar clave), eliminar |
| Perfiles | ver, crear, editar, eliminar |

Operar sobre un módulo exige poder verlo (el servidor lo valida; la matriz lo aplica sola al marcar).

## Perfiles de sistema

| Perfil | Permisos |
|---|---|
| OWNER | Todos, siempre (se re-sincroniza al arrancar si el catálogo crece). No se edita ni se elimina. |
| ADMIN | Todos, editable. |
| MEMBER | Trabajo diario; sin acciones masivas/Excel de tareas, sin borrar proyectos, sin escribir en Equipo ni colores, sin usuarios/perfiles. |
| VIEWER | Solo «ver» de tareas, proyectos, horas extras, recordatorios, incidentes, capacidad y equipo. |

La migración V10 los siembra y asigna a cada usuario el perfil de su rol: **nadie gana ni pierde acceso**, con dos matices
deliberados: (1) VIEWER ahora puede exportar (los exports son `POST` pero solo leen) y (2) la vista previa de una carga
Excel de tareas exige el permiso de cargar (antes MEMBER la veía pero no podía aplicarla).

## Reglas de jerarquía

- Un perfil es **superior** a otro si sus permisos son un superconjunto estricto; OWNER es superior a todos y solo un
  usuario OWNER gestiona propietarios. Perfiles con permisos iguales no se gestionan entre sí.
- Solo se pueden **asignar** y **editar** perfiles inferiores al propio; solo se **gestionan** (editar, clave, borrar)
  usuarios con perfil inferior.
- Nadie otorga un permiso que no tiene. Nadie cambia su propio perfil, se desactiva ni se borra. Siempre queda al
  menos un OWNER activo.
- Perfiles de sistema: no se eliminan ni se renombran. Un perfil personalizado solo se elimina sin usuarios asignados.

## Autorización

`RoleGuardFilter` lee usuario, perfil y permisos **de la base en cada llamada**: editar un perfil o cambiar el de alguien
surte efecto en la siguiente petición. `PermissionPolicy` es la única tabla ruta → permiso; una ruta sin mapear se
rechaza (403) y `PermissionPolicyTest` falla si un controlador nuevo no la declara. Un rechazo responde 403 con
`X-TaskTracker-Denied: role`; la interfaz muestra el mensaje y no cierra la sesión. `GET /auth/session` entrega perfil y
`permissions`; el front solo oculta o deshabilita (`Auth.can(...)`), nunca decide.

API: `GET/POST /api/profiles`, `GET /api/profiles/catalog`, `GET/PUT/DELETE /api/profiles/{id}`, `/api/users` con
`profileId`.

## Auditoría

Sin tabla de auditoría previa: los cambios de perfiles y usuarios (crear, modificar con permisos agregados/quitados,
eliminar, cambio de perfil de un usuario, cambio de clave) salen por los loggers `audit.profiles` y `audit.users`.

## Agregar un permiso nuevo

1. Agregarlo a `Permission` y a `PermissionPolicy`. 2. Decidir qué perfiles de sistema lo reciben (`ProfileDefaults`).
3. Migración Flyway que lo inserte para esos perfiles (OWNER lo recibe solo al arrancar; ADMIN/MEMBER/VIEWER no se
   pisan nunca). `ProfileMigrationTest` compara la migración con `ProfileDefaults`.

## Deuda y límites conocidos

- Controles finos dentro de pantallas (celdas editables del dashboard, arrastre en tablero) siguen visibles a quien solo
  ve; el servidor los rechaza con 403 y mensaje. Pendiente ocultarlos uno a uno.
- Forzar cambio de contraseña inicial y borrar la columna legada `role` siguen pendientes.

## Qué haría falta para portarlo a 7yrak/taskTracker (evaluación, no portado)

- **Roles KOVA**: allí OWNER/ADMIN/MEMBER/VIEWER vienen del grant (`KovaSecurity.GrantFilter`), sin `app_users`. Se
  reutilizarían `Permission`, `PermissionPolicy` y `ProfileDefaults` tal cual y el rol del grant se traduciría al perfil de
  sistema homónimo (permisos de fábrica, solo lectura). La administración de perfiles/usuarios y la migración de
  `app_users` **no aplican** en KOVA: la identidad y los roles los gobierna el portal.
- **Instalación local (un propietario)**: bastaría `OWNER` con todos los permisos; las pantallas Perfiles/Usuarios no se
  muestran. Si algún día hay varios usuarios locales, se porta el modelo completo.
- **Divergencias a resolver**: personal no tiene `app_users` ni `RoleGuardFilter`; en KOVA no existen Capacidad,
  Mantenedores ni Incidentes (`@Profile("!kova")`), así que `PermissionPolicy` debe mapear solo lo que exista por perfil;
  KOVA usa `ddl-auto=update` sin Flyway; la numeración de migraciones difiere (siguiente libre en personal: V9).
  El PR #26 (operaciones masivas solo OWNER/ADMIN) coincide con los permisos `*_BULK`/`*_IMPORT`.
- **Esfuerzo estimado**: bajo-medio para KOVA+local solo con catálogo y política (~1 PR, sin tablas nuevas); medio-alto si
  se quiere administración de perfiles también en local. Recomendación: portar primero catálogo + política + front
  `Auth.can`, y dejar la gestión de perfiles solo en evtc.
