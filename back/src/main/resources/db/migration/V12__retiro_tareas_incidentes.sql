-- Retiro de los módulos Dashboard, Tareas e Incidentes productivos.
--
-- NO borra datos de negocio: las tablas tasks, task_comments, task_assignees, prod_incident y prod_incident_log quedan
-- intactas (inertes, sin código que las lea). Solo se hace lo mínimo para que el resto siga funcionando:
--   1. Se sueltan las llaves foráneas desde tasks/task_assignees hacia projects y team_members; sin esto, un proyecto o
--      una persona con tareas antiguas ya no se podría eliminar, porque la aplicación dejó de conocer esas tablas.
--   2. Se quitan los permisos TASKS_* e INCIDENTS_* de los perfiles (ya no existen en el catálogo de permisos).
--   3. Se quitan las listas de Mantenedores de los módulos retirados.
-- Para eliminar también las tablas, ver docs/retiro-tareas-incidentes.md (script opcional, hacer respaldo antes).
ALTER TABLE IF EXISTS tasks DROP CONSTRAINT IF EXISTS fksfhn82y57i3k9uxww1s007acc;
ALTER TABLE IF EXISTS task_assignees DROP CONSTRAINT IF EXISTS fk930f4qf8b81ppo2go62xnwuj4;

DELETE FROM app_profile_permissions WHERE permission LIKE 'TASKS%' OR permission LIKE 'INCIDENTS%';

DELETE FROM catalog_option WHERE catalog IN ('TASK_STATUS', 'PRIORITY', 'INCIDENT_STATUS', 'ENVIRONMENT', 'EVIDENCE_TYPE');
