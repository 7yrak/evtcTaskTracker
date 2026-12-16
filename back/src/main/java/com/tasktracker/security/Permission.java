package com.tasktracker.security;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Catálogo cerrado de permisos: un módulo y una acción. El código ({@link #name()}) es lo que se guarda en
 * {@code app_profile_permissions}; agregar un permiso nuevo exige una migración que lo otorgue a los perfiles que
 * corresponda (OWNER lo recibe solo al arrancar, ver {@code ProfileService.ensureSystemProfiles}).
 */
public enum Permission {
    TASKS_VIEW(Module.TASKS, Action.VIEW), TASKS_CREATE(Module.TASKS, Action.CREATE), TASKS_EDIT(Module.TASKS, Action.EDIT),
    TASKS_DELETE(Module.TASKS, Action.DELETE), TASKS_BULK(Module.TASKS, Action.BULK), TASKS_IMPORT(Module.TASKS, Action.IMPORT),

    PROJECTS_VIEW(Module.PROJECTS, Action.VIEW), PROJECTS_CREATE(Module.PROJECTS, Action.CREATE),
    PROJECTS_EDIT(Module.PROJECTS, Action.EDIT), PROJECTS_DELETE(Module.PROJECTS, Action.DELETE),

    OVERTIME_VIEW(Module.OVERTIME, Action.VIEW), OVERTIME_CREATE(Module.OVERTIME, Action.CREATE),
    OVERTIME_EDIT(Module.OVERTIME, Action.EDIT), OVERTIME_DELETE(Module.OVERTIME, Action.DELETE),
    OVERTIME_IMPORT(Module.OVERTIME, Action.IMPORT),

    REMINDERS_VIEW(Module.REMINDERS, Action.VIEW), REMINDERS_CREATE(Module.REMINDERS, Action.CREATE),
    REMINDERS_EDIT(Module.REMINDERS, Action.EDIT), REMINDERS_DELETE(Module.REMINDERS, Action.DELETE),

    INCIDENTS_VIEW(Module.INCIDENTS, Action.VIEW), INCIDENTS_EDIT(Module.INCIDENTS, Action.EDIT),
    INCIDENTS_DELETE(Module.INCIDENTS, Action.DELETE), INCIDENTS_BULK(Module.INCIDENTS, Action.BULK),
    INCIDENTS_IMPORT(Module.INCIDENTS, Action.IMPORT),

    CAPACITY_VIEW(Module.CAPACITY, Action.VIEW), CAPACITY_EDIT(Module.CAPACITY, Action.EDIT),

    TEAM_VIEW(Module.TEAM, Action.VIEW), TEAM_CREATE(Module.TEAM, Action.CREATE), TEAM_EDIT(Module.TEAM, Action.EDIT),
    TEAM_DELETE(Module.TEAM, Action.DELETE), TEAM_IMPORT(Module.TEAM, Action.IMPORT),

    CATALOGS_EDIT(Module.CATALOGS, Action.EDIT),
    SETTINGS_EDIT(Module.SETTINGS, Action.EDIT),

    USERS_VIEW(Module.USERS, Action.VIEW), USERS_CREATE(Module.USERS, Action.CREATE), USERS_EDIT(Module.USERS, Action.EDIT),
    USERS_DELETE(Module.USERS, Action.DELETE),

    PROFILES_VIEW(Module.PROFILES, Action.VIEW), PROFILES_CREATE(Module.PROFILES, Action.CREATE),
    PROFILES_EDIT(Module.PROFILES, Action.EDIT), PROFILES_DELETE(Module.PROFILES, Action.DELETE);

    public enum Module {
        TASKS("Tareas"), PROJECTS("Proyectos"), OVERTIME("Horas extras"), REMINDERS("Recordatorios"),
        INCIDENTS("Incidentes productivos"), CAPACITY("Capacidad"), TEAM("Equipo"), CATALOGS("Mantenedores"),
        SETTINGS("Configuración (colores)"), USERS("Usuarios"), PROFILES("Perfiles");

        public final String label;

        Module(String label) { this.label = label; }
    }

    public enum Action {
        VIEW("Ver"), CREATE("Crear"), EDIT("Editar"), DELETE("Eliminar"),
        BULK("Acciones masivas"), IMPORT("Cargar Excel");

        public final String label;

        Action(String label) { this.label = label; }
    }

    public final Module module;
    public final Action action;

    Permission(Module module, Action action) {
        this.module = module;
        this.action = action;
    }

    /** El permiso de ver del mismo módulo, si el módulo lo tiene: sin poder ver no se puede operar. */
    public Optional<Permission> viewOfModule() {
        return action == Action.VIEW ? Optional.empty() : Arrays.stream(values())
            .filter(p -> p.module == module && p.action == Action.VIEW).findFirst();
    }

    public static Set<Permission> all() {
        return EnumSet.allOf(Permission.class);
    }

    /** Lectura tolerante: un código desconocido (por ejemplo de una versión futura) se ignora, nunca otorga nada. */
    public static Set<Permission> parse(Iterable<String> codes) {
        Set<Permission> out = EnumSet.noneOf(Permission.class);
        for (String code : codes) {
            try { out.add(valueOf(code)); } catch (IllegalArgumentException ignored) { /* código desconocido */ }
        }
        return out;
    }

    /** Catálogo para la matriz de la interfaz: módulos en orden, con las acciones que cada uno ofrece. */
    public record ModuleView(String module, String label, List<ActionView> actions) {}

    public record ActionView(String action, String label, String permission) {}

    public static List<ModuleView> catalog() {
        return Arrays.stream(Module.values()).map(m -> new ModuleView(m.name(), m.label,
            Arrays.stream(values()).filter(p -> p.module == m)
                .map(p -> new ActionView(p.action.name(), p.action.label, p.name())).toList())).toList();
    }
}
