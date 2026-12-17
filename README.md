# TaskTracker · Evertec

Gestor de capacidad del equipo, proyectos y horas extras de uso interno de Evertec, con **login local propio** (usuarios y roles OWNER, ADMIN, MEMBER y VIEWER en base de datos).
Se versiona y despliega desde este repositorio.

- `back/`: API Spring Boot (Java 21, Maven, PostgreSQL + Flyway). Ver [`back/README.md`](back/README.md) y [`back/docs/roles.md`](back/docs/roles.md).
- `front/`: aplicación Angular 21. Ver [`front/README.md`](front/README.md).
- `deploy/` y `Jenkinsfile`: despliegue automático por Jenkins (el job revisa `main` periódicamente).
- `docs/`: diagrama de componentes para arquitectura (`.drawio` editable, `.png`, `.pdf`).

La pantalla principal es **Capacidad**. Los módulos Dashboard, Tareas e Incidentes productivos se retiraron de esta versión
(ver [`back/docs/retiro-tareas-incidentes.md`](back/docs/retiro-tareas-incidentes.md)).

![Componentes](docs/tasktracker-evtc-componentes.png)

## Marca corporativa

El nombre de la empresa y el logo se configuran en un solo archivo: [`front/src/app/core/branding.ts`](front/src/app/core/branding.ts).
Para usar el logo oficial, copie el archivo a `front/public/` e indique su nombre en `logoUrl`. El repositorio no incluye logos ni marcas oficiales de Evertec.

## Colores configurables

Todos los colores se administran desde **Configuración › Apariencia › Colores y marca** (solo OWNER/ADMIN), con vista previa,
botón «Restaurar» por color y para todo, y verificación de contraste WCAG AA. Se guardan en la base (tabla `app_theme`, API `/api/theme`)
y aplican a todos los usuarios. Detalle y cómo agregar un color nuevo: [`docs/colores-y-carga-de-equipo.md`](docs/colores-y-carga-de-equipo.md).

## Cargar el equipo por planilla

En **Equipo** (y en **Capacidad › Equipo por día / Disponibilidad**) el botón «Cargar desde Excel» permite descargar una plantilla,
revisar fila por fila y confirmar. Solo OWNER/ADMIN. Ver [`docs/colores-y-carga-de-equipo.md`](docs/colores-y-carga-de-equipo.md).

Uso interno de Evertec.

Las verificaciones automáticas están en `.github/workflows/`.
