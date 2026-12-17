# Ficha de proyecto

La ficha reúne datos existentes sin modificar el esquema. Usa la sesión del login local y sus permisos (ver `roles.md`).

`GET /api/projects/{id}/detail` devuelve el proyecto, sus miembros vinculados y sus horas extras. Incluye proyectos finalizados, cerrados o detenidos, que siguen consultables desde su ficha. El equipo reúne solo los miembros vinculados explícitamente al proyecto.

La interfaz `/projects/:id` ofrece el resumen del proyecto, el equipo y las horas extras. Los enlaces a la gestión de horas preservan el filtro del proyecto.

Los proyectos ya no calculan avance ni estado a partir de tareas (el módulo Tareas se retiró, ver `retiro-tareas-incidentes.md`): el estado lo define el usuario.

## Verificación

`mvn test` cubre `ProjectDetailApiTest`: aislamiento por proyecto, consulta de proyectos cerrados, protección de sesión y proyecto inexistente.
