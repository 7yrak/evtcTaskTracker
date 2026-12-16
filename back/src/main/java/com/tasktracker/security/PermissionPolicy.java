package com.tasktracker.security;

import static com.tasktracker.security.Permission.*;

import java.util.Set;

/**
 * Qué permiso exige cada endpoint de {@code /api/**}. Es la única tabla de autorización: {@link RoleGuardFilter} la
 * consulta en cada llamada y {@code PermissionPolicyTest} comprueba que todo controlador esté cubierto.
 *
 * <p>Resultados: un conjunto vacío significa «basta con estar autenticado» (datos de referencia que la interfaz
 * necesita para arrancar); {@code null} significa ruta no mapeada y se rechaza (cerrado por defecto).
 */
final class PermissionPolicy {

    static final Set<Permission> AUTHENTICATED = Set.of();
    private static final Set<String> SAFE = Set.of("GET", "HEAD", "OPTIONS");

    private PermissionPolicy() {}

    /** Un permiso cualquiera del conjunto basta para pasar. {@code null} = ruta sin mapear. */
    static Set<Permission> required(String method, String rawPath) {
        String path = normalize(rawPath);
        boolean read = SAFE.contains(method);
        String[] p = path.split("/"); // ["", "api", modulo, ...]
        if (p.length < 3 || !p[1].equals("api")) return null;
        int n = p.length - 3; // segmentos después del módulo
        return switch (p[2]) {
            case "stats" -> read && n == 0 ? AUTHENTICATED : null;
            case "theme" -> n != 0 ? null : read ? AUTHENTICATED : isOneOf(method, "PUT", "DELETE") ? Set.of(SETTINGS_EDIT) : null;
            case "catalogs" -> read ? AUTHENTICATED : Set.of(CATALOGS_EDIT);
            case "tasks" -> tasks(method, p, n);
            case "projects" -> projects(method, p, n);
            case "overtime" -> overtime(method, p, n);
            case "reminders" -> reminders(method, p, n);
            case "production-incidents" -> incidents(method, p, n);
            case "capacity" -> read ? Set.of(CAPACITY_VIEW) : Set.of(CAPACITY_EDIT);
            case "members" -> members(method, p, n);
            case "users" -> users(method, p, n);
            case "profiles" -> profiles(method, p, n);
            default -> null;
        };
    }

    private static Set<Permission> tasks(String m, String[] p, int n) {
        String a = n >= 1 ? p[3] : "";
        if (SAFE.contains(m)) return Set.of(TASKS_VIEW);
        return switch (m) {
            case "POST" -> n == 0 ? Set.of(TASKS_CREATE)
                : n == 1 && a.equals("bulk-delete") ? Set.of(TASKS_BULK)
                : n == 2 && a.equals("export") && p[4].equals("view") ? Set.of(TASKS_VIEW)
                : n == 2 && a.equals("import") && isOneOf(p[4], "preview", "apply") ? Set.of(TASKS_IMPORT)
                : n == 2 && p[4].equals("comments") ? Set.of(TASKS_EDIT) : null;
            case "PUT" -> n == 1 ? Set.of(TASKS_EDIT) : n == 3 && p[4].equals("comments") ? Set.of(TASKS_EDIT) : null;
            case "PATCH" -> a.equals("bulk") && n == 1 ? Set.of(TASKS_EDIT)
                : n == 2 && isOneOf(p[4], "status", "hierarchy") ? Set.of(TASKS_EDIT) : null;
            case "DELETE" -> n == 0 ? Set.of(TASKS_BULK) : n == 1 ? Set.of(TASKS_DELETE)
                : n == 3 && p[4].equals("comments") ? Set.of(TASKS_EDIT) : null;
            default -> null;
        };
    }

    private static Set<Permission> projects(String m, String[] p, int n) {
        if (SAFE.contains(m)) return Set.of(PROJECTS_VIEW);
        return switch (m) {
            case "POST" -> n == 0 ? Set.of(PROJECTS_CREATE) : n == 3 && p[4].equals("members") ? Set.of(PROJECTS_EDIT) : null;
            case "PUT" -> n == 1 ? Set.of(PROJECTS_EDIT) : null;
            case "DELETE" -> n == 1 ? Set.of(PROJECTS_DELETE) : n == 3 && p[4].equals("members") ? Set.of(PROJECTS_EDIT) : null;
            default -> null;
        };
    }

    private static Set<Permission> overtime(String m, String[] p, int n) {
        String a = n >= 1 ? p[3] : "";
        if (SAFE.contains(m)) return Set.of(OVERTIME_VIEW);
        return switch (m) {
            case "POST" -> n == 0 ? Set.of(OVERTIME_CREATE)
                : n == 2 && a.equals("import") && p[4].equals("excel") ? Set.of(OVERTIME_IMPORT)
                : n == 2 && a.equals("export") && p[4].equals("excel") ? Set.of(OVERTIME_VIEW) : null;
            case "PUT" -> n == 1 ? Set.of(OVERTIME_EDIT) : null;
            case "DELETE" -> n == 1 ? Set.of(OVERTIME_DELETE) : null;
            default -> null;
        };
    }

    private static Set<Permission> reminders(String m, String[] p, int n) {
        if (SAFE.contains(m)) return Set.of(REMINDERS_VIEW);
        return switch (m) {
            case "POST" -> n == 0 ? Set.of(REMINDERS_CREATE) : n == 2 && p[4].equals("comments") ? Set.of(REMINDERS_EDIT) : null;
            case "PUT" -> n == 1 ? Set.of(REMINDERS_EDIT) : null;
            case "DELETE" -> n == 1 ? Set.of(REMINDERS_DELETE) : null;
            default -> null;
        };
    }

    private static Set<Permission> incidents(String m, String[] p, int n) {
        String a = n >= 1 ? p[3] : "";
        if (SAFE.contains(m)) return Set.of(INCIDENTS_VIEW);
        return switch (m) {
            case "POST" -> n != 1 ? null
                : a.equals("bulk-edit") ? Set.of(INCIDENTS_EDIT)
                : a.equals("bulk-delete") ? Set.of(INCIDENTS_BULK)
                : isOneOf(a, "preview", "apply") ? Set.of(INCIDENTS_IMPORT) : null;
            case "PUT" -> n == 1 ? Set.of(INCIDENTS_EDIT) : null;
            case "DELETE" -> n == 1 ? Set.of(INCIDENTS_DELETE) : null;
            default -> null;
        };
    }

    private static Set<Permission> members(String m, String[] p, int n) {
        String a = n >= 1 ? p[3] : "";
        if (SAFE.contains(m)) return Set.of(TEAM_VIEW);
        return switch (m) {
            case "POST" -> n == 0 ? Set.of(TEAM_CREATE)
                : n == 2 && a.equals("import") && isOneOf(p[4], "preview", "apply") ? Set.of(TEAM_IMPORT)
                : n == 2 && isOneOf(p[4], "deactivate", "reactivate") ? Set.of(TEAM_EDIT) : null;
            case "PUT" -> n == 1 ? Set.of(TEAM_EDIT) : null;
            case "DELETE" -> n == 1 ? Set.of(TEAM_DELETE) : null;
            default -> null;
        };
    }

    private static Set<Permission> users(String m, String[] p, int n) {
        if (SAFE.contains(m)) return Set.of(USERS_VIEW);
        return switch (m) {
            case "POST" -> n == 0 ? Set.of(USERS_CREATE) : n == 2 && p[4].equals("password") ? Set.of(USERS_EDIT) : null;
            case "PUT" -> n == 1 ? Set.of(USERS_EDIT) : null;
            case "DELETE" -> n == 1 ? Set.of(USERS_DELETE) : null;
            default -> null;
        };
    }

    /** Leer perfiles también sirve a quien crea o edita usuarios: necesita el selector de perfil. */
    private static Set<Permission> profiles(String m, String[] p, int n) {
        if (SAFE.contains(m)) return Set.of(PROFILES_VIEW, USERS_CREATE, USERS_EDIT);
        return switch (m) {
            case "POST" -> n == 0 ? Set.of(PROFILES_CREATE) : null;
            case "PUT" -> n == 1 ? Set.of(PROFILES_EDIT) : null;
            case "DELETE" -> n == 1 ? Set.of(PROFILES_DELETE) : null;
            default -> null;
        };
    }

    private static boolean isOneOf(String value, String... options) {
        for (String o : options) if (o.equals(value)) return true;
        return false;
    }

    private static String normalize(String path) {
        return path.endsWith("/") && path.length() > 1 ? path.substring(0, path.length() - 1) : path;
    }
}
