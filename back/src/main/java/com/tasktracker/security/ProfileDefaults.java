package com.tasktracker.security;

import static com.tasktracker.security.Permission.*;

import java.util.EnumSet;
import java.util.Set;

/**
 * Permisos de fábrica de los perfiles de sistema. Reproducen exactamente lo que cada rol podía hacer antes de existir
 * los perfiles (ver {@code docs/perfiles-y-permisos.md}). La migración V10 siembra los mismos conjuntos y
 * {@code ProfileMigrationTest} comprueba que no se desalineen.
 */
final class ProfileDefaults {

    private ProfileDefaults() {}

    static Set<Permission> of(String code) {
        return switch (code) {
            case AppProfile.OWNER, AppProfile.ADMIN -> Permission.all();
            case AppProfile.MEMBER -> member();
            case AppProfile.VIEWER -> viewer();
            default -> throw new IllegalArgumentException("Perfil de sistema desconocido: " + code);
        };
    }

    static String name(String code) {
        return switch (code) {
            case AppProfile.OWNER -> "Propietario";
            case AppProfile.ADMIN -> "Administrador";
            case AppProfile.MEMBER -> "Miembro";
            default -> "Solo lectura";
        };
    }

    static String description(String code) {
        return switch (code) {
            case AppProfile.OWNER -> "Acceso total. Siempre conserva todos los permisos y es el único que gestiona propietarios.";
            case AppProfile.ADMIN -> "Todo en los datos y gestión de usuarios y perfiles de menor alcance que el suyo.";
            case AppProfile.MEMBER -> "Trabajo diario: tareas, proyectos, horas extras, recordatorios, incidentes y capacidad.";
            default -> "Consulta toda la información operativa sin modificarla.";
        };
    }

    private static Set<Permission> member() {
        Set<Permission> p = EnumSet.of(
            TASKS_VIEW, TASKS_CREATE, TASKS_EDIT, TASKS_DELETE,
            PROJECTS_VIEW, PROJECTS_CREATE, PROJECTS_EDIT,
            OVERTIME_VIEW, OVERTIME_CREATE, OVERTIME_EDIT, OVERTIME_DELETE,
            REMINDERS_VIEW, REMINDERS_CREATE, REMINDERS_EDIT, REMINDERS_DELETE,
            INCIDENTS_VIEW, INCIDENTS_EDIT, INCIDENTS_DELETE, INCIDENTS_BULK, INCIDENTS_IMPORT,
            CAPACITY_VIEW, CAPACITY_EDIT, TEAM_VIEW, CATALOGS_EDIT);
        return p;
    }

    private static Set<Permission> viewer() {
        return EnumSet.of(TASKS_VIEW, PROJECTS_VIEW, OVERTIME_VIEW, REMINDERS_VIEW, INCIDENTS_VIEW, CAPACITY_VIEW, TEAM_VIEW);
    }
}
