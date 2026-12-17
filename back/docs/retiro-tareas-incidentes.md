# Retiro de Dashboard, Tareas e Incidentes productivos

Evertec no usa estos tres módulos, así que se quitaron del código (front y back). La pantalla principal es **Capacidad**
(`/` y cualquier ruta desconocida redirigen a `/capacity`; también el destino por defecto tras iniciar sesión).

## Qué se conserva

Capacidad, Proyectos (listado y ficha: datos, equipo y horas extras), Horas extras, Equipo, Recordatorios, Configuración
(colores, estados de proyecto y recordatorio, ausencias, jornada, feriados), Usuarios y Perfiles. El estado de un proyecto
ya no se deriva de tareas: lo fija el usuario.

## Qué pasa con la base de datos (decisión)

La migración `V12__retiro_tareas_incidentes.sql` es **no destructiva para datos de negocio**:

| Acción | Efecto |
|---|---|
| Suelta las llaves foráneas de `tasks` → `projects` y `task_assignees` → `team_members` | Sin esto, un proyecto o una persona con tareas antiguas no se podría eliminar. Los datos siguen ahí. |
| Borra los permisos `TASKS_*` e `INCIDENTS_*` de `app_profile_permissions` | Ya no existen en el catálogo; son configuración, no datos de negocio. |
| Borra de `catalog_option` las listas `TASK_STATUS`, `PRIORITY`, `INCIDENT_STATUS`, `ENVIRONMENT`, `EVIDENCE_TYPE` | Configuración de módulos retirados. |

Las tablas `tasks`, `task_comments`, `task_assignees`, `prod_incident` y `prod_incident_log` **quedan intactas pero sin uso**
(ningún código las lee ni escribe). Recomendación: dejarlas un ciclo de despliegue y, cuando Evertec confirme que no se
necesitan, eliminarlas con el script de abajo **después de un respaldo** (`pg_dump`). No se incluye como migración para
que el borrado sea una decisión explícita y no automática en el despliegue.

```sql
-- Opcional y destructivo: ejecutar solo con respaldo y autorización.
DROP TABLE IF EXISTS task_comments, task_assignees, tasks, prod_incident_log, prod_incident;
```

## Compatibilidad de la API

Dejaron de existir `/api/tasks`, `/api/stats` y `/api/production-incidents` (ahora 403 por «ruta sin mapear», cerrado por
defecto). Cambios de contrato en endpoints que se conservan:

- `GET /api/projects` y `/api/projects/{id}/detail`: sin `totalTasks`, `doneTasks`, `inProgressTasks`, `progressActual`,
  `progressExpected` ni la lista `tasks`.
- `GET /api/members`: sin `taskCount`. `GET /api/members/{id}/usage`: sin `pendingTasks` ni `doneTasks`.
- `POST /api/members/{id}/deactivate`: el cuerpo ya no lleva `reassignTo`, solo `endAssignments`.
