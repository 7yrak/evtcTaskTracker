# Listas de Configuración

Todas las listas admiten valores nuevos. Los de fábrica conservan su lógica (se renombran u ocultan, no se borran).

- Estado de proyecto propio: el proyecto se considera activo.
- Estado de recordatorio propio: el recordatorio se considera abierto.

## Si Configuración dice que la base todavía limita una lista

Al arrancar, la aplicación intenta quitar las restricciones antiguas, pero no puede en tablas cuyo dueño es otro
usuario. Ejecuta esto una vez como dueño de las tablas (por ejemplo, `postgres`):

```sql
ALTER TABLE projects DROP CONSTRAINT IF EXISTS projects_status_check;
ALTER TABLE reminders DROP CONSTRAINT IF EXISTS reminders_status_check;
```
