-- Script de datos de ejemplo - ejecutar manualmente después de arrancar la app
-- (las tablas se crean automáticamente con ddl-auto=update)

-- Proyectos
INSERT INTO projects (name, description, color, status) VALUES
  ('Angular Frontend', 'Desarrollo del frontend con Angular y Material', '#e91e63', 'IN_PROGRESS'),
  ('Spring Boot API', 'Backend REST API con Spring Boot y JPA', '#3f51b5', 'IN_PROGRESS'),
  ('PostgreSQL DB', 'Diseño de base de datos y migraciones', '#009688', 'ON_HOLD')
ON CONFLICT DO NOTHING;

-- Miembros del equipo
INSERT INTO team_members (name, email, role) VALUES
  ('Ana García',    'ana@empresa.com',    'Frontend Developer'),
  ('Carlos López',  'carlos@empresa.com', 'Backend Developer'),
  ('María Torres',  'maria@empresa.com',  'Full Stack Developer'),
  ('Luis Pérez',    'luis@empresa.com',   'DBA / DevOps')
ON CONFLICT DO NOTHING;
