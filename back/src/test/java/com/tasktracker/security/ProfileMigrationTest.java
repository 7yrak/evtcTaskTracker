package com.tasktracker.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

/** V10 convierte los roles existentes en perfiles de sistema sin cambiar lo que cada usuario puede hacer. */
class ProfileMigrationTest {

    private static final String URL = "jdbc:h2:mem:profiles_mig;MODE=PostgreSQL;DB_CLOSE_DELAY=-1";

    @Test
    void seededProfilesEqualTheCodeDefaultsAndUsersKeepTheirRole() throws Exception {
        Flyway before = Flyway.configure().dataSource(URL, "sa", "").locations("classpath:db/migration")
            .baselineOnMigrate(true).baselineVersion("1").target("9").load();
        try (Connection c = DriverManager.getConnection(URL, "sa", ""); var s = c.createStatement()) {
            s.execute("CREATE TABLE projects(id bigint PRIMARY KEY)");
            s.execute("CREATE TABLE team_members(id bigint PRIMARY KEY, role varchar(255))");
            before.migrate();
            for (String role : new String[]{"OWNER", "ADMIN", "MEMBER", "VIEWER"}) {
                s.execute("INSERT INTO app_users(username, display_name, password_hash, role) VALUES ('" + role.toLowerCase()
                    + "', '" + role + "', 'x', '" + role + "')");
            }
            Flyway.configure().dataSource(URL, "sa", "").locations("classpath:db/migration")
                .baselineOnMigrate(true).baselineVersion("1").load().migrate();

            for (String code : new String[]{"OWNER", "ADMIN", "MEMBER", "VIEWER"}) {
                Set<String> granted = new HashSet<>();
                try (var rs = s.executeQuery("SELECT pp.permission FROM app_profile_permissions pp JOIN app_profiles p "
                    + "ON p.id = pp.profile_id WHERE p.code = '" + code + "'")) {
                    while (rs.next()) granted.add(rs.getString(1));
                }
                Set<String> expected = new HashSet<>();
                ProfileDefaults.of(code).forEach(p -> expected.add(p.name()));
                assertEquals(expected, granted, "permisos sembrados de " + code);
            }
            try (var rs = s.executeQuery("SELECT u.username, p.code, p.is_system FROM app_users u JOIN app_profiles p "
                + "ON p.id = u.profile_id ORDER BY u.username")) {
                int rows = 0;
                while (rs.next()) {
                    rows++;
                    assertEquals(rs.getString(1).toUpperCase(), rs.getString(2));
                    assertTrue(rs.getBoolean(3));
                }
                assertEquals(4, rows);
            }
            // La columna legada queda opcional: un usuario nuevo con perfil propio no necesita rol.
            s.execute("INSERT INTO app_users(username, display_name, password_hash, profile_id) SELECT 'sinrol', 'x', 'x', id FROM app_profiles WHERE code = 'VIEWER'");
        }
        assertEquals(EnumSet.allOf(Permission.class), ProfileDefaults.of("OWNER"));
    }
}
