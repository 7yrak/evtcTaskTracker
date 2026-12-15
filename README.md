# TaskTracker (versión independiente)

Gestor de proyectos y tareas con **login local propio**. Es un producto aparte de `7yrak/taskTracker`: no depende de
Authelia ni de KOVA y se versiona en este repositorio.

- `back/`: API Spring Boot (Java 21, Maven, PostgreSQL + Flyway). Ver [`back/README.md`](back/README.md) y [`back/docs/roles.md`](back/docs/roles.md).
- `front/`: aplicación Angular 21. Ver [`front/README.md`](front/README.md).

![Componentes](docs/tasktracker-evtc-componentes.png)

Origen: parte de `taskTracker@5468a0e` (sin historial). Las verificaciones automáticas están en `.github/workflows/`.
