package com.tasktracker.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:roles;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.jpa.show-sql=false"})
@AutoConfigureMockMvc
class RoleAccessTest extends AuthTestSupport {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;

    @Autowired AppProfileRepository profiles;

    @BeforeEach
    void seed() {
        seedSystemUsers(users, profiles, encoder);
        users.findByUsername("viewer").ifPresent(u -> {
            u.setEnabled(true);
            u.setProfile(profiles.findByCode("VIEWER").orElseThrow());
            users.save(u);
        });
    }

    private static RequestPostProcessor as(String role) {
        return user(role.toLowerCase()).roles(role);
    }

    @Test
    void policyMatchesTheDocumentedTable() {
        var member = ProfileDefaults.of("MEMBER");
        var viewer = ProfileDefaults.of("VIEWER");
        // Solo OWNER y ADMIN (todos los permisos): masivas, borrar proyectos, equipo, colores, usuarios, perfiles.
        for (String[] r : new String[][]{{"DELETE", "/api/tasks"}, {"DELETE", "/api/projects/4"}, {"POST", "/api/tasks/bulk-delete"},
            {"POST", "/api/tasks/import/apply"}, {"POST", "/api/overtime/import/excel"}, {"PUT", "/api/members/3"},
            {"POST", "/api/members/import/apply"}, {"PUT", "/api/theme"}, {"DELETE", "/api/theme"}, {"GET", "/api/users"},
            {"POST", "/api/profiles"}}) {
            org.junit.jupiter.api.Assertions.assertFalse(RoleGuardFilter.allowed(member, r[0], r[1]), "MEMBER " + r[0] + " " + r[1]);
            org.junit.jupiter.api.Assertions.assertTrue(RoleGuardFilter.allowed(Permission.all(), r[0], r[1]), "ADMIN " + r[0] + " " + r[1]);
        }
        // MEMBER sigue trabajando a diario.
        for (String[] r : new String[][]{{"POST", "/api/tasks"}, {"DELETE", "/api/tasks/9"}, {"PATCH", "/api/tasks/bulk"},
            {"PUT", "/api/projects/2"}, {"POST", "/api/overtime"}, {"PUT", "/api/capacity/project/1"}, {"GET", "/api/members"},
            {"GET", "/api/theme"}, {"POST", "/api/production-incidents/bulk-delete"}}) {
            org.junit.jupiter.api.Assertions.assertTrue(RoleGuardFilter.allowed(member, r[0], r[1]), "MEMBER " + r[0] + " " + r[1]);
        }
        // VIEWER solo lee (los POST de exportar son lecturas).
        org.junit.jupiter.api.Assertions.assertTrue(RoleGuardFilter.allowed(viewer, "GET", "/api/tasks"));
        org.junit.jupiter.api.Assertions.assertTrue(RoleGuardFilter.allowed(viewer, "POST", "/api/tasks/export/view"));
        org.junit.jupiter.api.Assertions.assertFalse(RoleGuardFilter.allowed(viewer, "POST", "/api/tasks"));
        org.junit.jupiter.api.Assertions.assertFalse(RoleGuardFilter.allowed(viewer, "GET", "/api/users"));
        org.junit.jupiter.api.Assertions.assertFalse(RoleGuardFilter.allowed(viewer, "GET", "/api/profiles"));
        // Ruta sin mapear: cerrado por defecto, incluso para todos los permisos.
        org.junit.jupiter.api.Assertions.assertFalse(RoleGuardFilter.allowed(Permission.all(), "GET", "/api/nueva-cosa"));
        org.junit.jupiter.api.Assertions.assertFalse(RoleGuardFilter.allowed(Permission.all(), "PATCH", "/api/users/3"));
    }

    @Test
    void viewerReadsButCannotWrite() throws Exception {
        mvc.perform(get("/api/projects").with(as("VIEWER"))).andExpect(status().isOk());
        mvc.perform(post("/api/projects").with(as("VIEWER")).with(csrf()).contentType("application/json")
                .content("{\"name\":\"X\"}"))
            .andExpect(status().isForbidden()).andExpect(header().string("X-TaskTracker-Denied", "role"));
    }

    @Test
    void memberWorksDailyButCannotDoMassOrTeamOperations() throws Exception {
        mvc.perform(post("/api/projects").with(as("MEMBER")).with(csrf()).contentType("application/json")
                .content("{\"name\":\"Proyecto de member\"}"))
            .andExpect(status().isCreated());
        mvc.perform(delete("/api/tasks").with(as("MEMBER")).with(csrf()))
            .andExpect(status().isForbidden()).andExpect(header().string("X-TaskTracker-Denied", "role"));
        mvc.perform(post("/api/members").with(as("MEMBER")).with(csrf()).contentType("application/json").content("{}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void onlyOwnerAndAdminSeeTheUserList() throws Exception {
        mvc.perform(get("/api/users").with(as("OWNER"))).andExpect(status().isOk());
        mvc.perform(get("/api/users").with(as("ADMIN"))).andExpect(status().isOk());
        mvc.perform(get("/api/users").with(as("MEMBER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/users").with(as("VIEWER"))).andExpect(status().isForbidden());
    }

    @Test
    void sessionShowsTheRole() throws Exception {
        mvc.perform(get("/auth/session").with(as("MEMBER")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("MEMBER")).andExpect(jsonPath("$.username").value("member"));
    }

    @Test
    void aDisabledUserLosesAccessImmediately() throws Exception {
        AppUser viewer = users.findByUsername("viewer").orElseThrow();
        viewer.setEnabled(false);
        users.save(viewer);
        mvc.perform(get("/api/projects").with(as("VIEWER"))).andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/login").with(csrf()).param("username", "viewer").param("password", PASSWORD))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void aRoleChangeAppliesWithoutNewLogin() throws Exception {
        AppUser viewer = users.findByUsername("viewer").orElseThrow();
        viewer.setProfile(profiles.findByCode("MEMBER").orElseThrow());
        users.save(viewer);
        mvc.perform(post("/api/projects").with(as("VIEWER")).with(csrf()).contentType("application/json")
                .content("{\"name\":\"Ya puede\"}"))
            .andExpect(status().isCreated());
    }

    @Test
    void anyRoleCanChangeItsOwnPassword() throws Exception {
        mvc.perform(post("/auth/password").with(as("VIEWER")).with(csrf()).contentType("application/json")
                .content("{\"currentPassword\":\"incorrecta\",\"newPassword\":\"una-clave-nueva-1\"}"))
            .andExpect(status().isForbidden());
        mvc.perform(post("/auth/password").with(as("VIEWER")).with(csrf()).contentType("application/json")
                .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"corta\"}"))
            .andExpect(status().isBadRequest());
    }
}
