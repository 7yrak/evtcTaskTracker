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

    @BeforeEach
    void seed() {
        for (UserRole role : UserRole.values()) {
            String name = role.name().toLowerCase();
            if (users.existsByUsername(name)) continue;
            AppUser u = new AppUser();
            u.setUsername(name);
            u.setDisplayName(name);
            u.setRole(role);
            u.setPasswordHash(encoder.encode(PASSWORD));
            users.save(u);
        }
        users.findByUsername("viewer").ifPresent(u -> { u.setEnabled(true); u.setRole(UserRole.VIEWER); users.save(u); });
    }

    private static RequestPostProcessor as(UserRole role) {
        return user(role.name().toLowerCase()).roles(role.name());
    }

    @Test
    void adminOnlyRulesMatchTheDocumentedTable() {
        org.junit.jupiter.api.Assertions.assertTrue(RoleGuardFilter.adminOnly("DELETE", "/api/tasks"));
        org.junit.jupiter.api.Assertions.assertTrue(RoleGuardFilter.adminOnly("DELETE", "/api/projects/4"));
        org.junit.jupiter.api.Assertions.assertTrue(RoleGuardFilter.adminOnly("POST", "/api/tasks/bulk-delete"));
        org.junit.jupiter.api.Assertions.assertTrue(RoleGuardFilter.adminOnly("PUT", "/api/members/3"));
        org.junit.jupiter.api.Assertions.assertTrue(RoleGuardFilter.adminOnly("PUT", "/api/theme"));
        org.junit.jupiter.api.Assertions.assertTrue(RoleGuardFilter.adminOnly("POST", "/api/members/import/apply"));
        org.junit.jupiter.api.Assertions.assertFalse(RoleGuardFilter.adminOnly("GET", "/api/theme"));
        org.junit.jupiter.api.Assertions.assertFalse(RoleGuardFilter.adminOnly("DELETE", "/api/tasks/9"));
        org.junit.jupiter.api.Assertions.assertFalse(RoleGuardFilter.adminOnly("GET", "/api/members"));
    }

    @Test
    void viewerReadsButCannotWrite() throws Exception {
        mvc.perform(get("/api/projects").with(as(UserRole.VIEWER))).andExpect(status().isOk());
        mvc.perform(post("/api/projects").with(as(UserRole.VIEWER)).with(csrf()).contentType("application/json")
                .content("{\"name\":\"X\"}"))
            .andExpect(status().isForbidden()).andExpect(header().string("X-TaskTracker-Denied", "role"));
    }

    @Test
    void memberWorksDailyButCannotDoMassOrTeamOperations() throws Exception {
        mvc.perform(post("/api/projects").with(as(UserRole.MEMBER)).with(csrf()).contentType("application/json")
                .content("{\"name\":\"Proyecto de member\"}"))
            .andExpect(status().isCreated());
        mvc.perform(delete("/api/tasks").with(as(UserRole.MEMBER)).with(csrf()))
            .andExpect(status().isForbidden()).andExpect(header().string("X-TaskTracker-Denied", "role"));
        mvc.perform(post("/api/members").with(as(UserRole.MEMBER)).with(csrf()).contentType("application/json").content("{}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void onlyOwnerAndAdminSeeTheUserList() throws Exception {
        mvc.perform(get("/api/users").with(as(UserRole.OWNER))).andExpect(status().isOk());
        mvc.perform(get("/api/users").with(as(UserRole.ADMIN))).andExpect(status().isOk());
        mvc.perform(get("/api/users").with(as(UserRole.MEMBER))).andExpect(status().isForbidden());
        mvc.perform(get("/api/users").with(as(UserRole.VIEWER))).andExpect(status().isForbidden());
    }

    @Test
    void sessionShowsTheRole() throws Exception {
        mvc.perform(get("/auth/session").with(as(UserRole.MEMBER)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("MEMBER")).andExpect(jsonPath("$.username").value("member"));
    }

    @Test
    void aDisabledUserLosesAccessImmediately() throws Exception {
        AppUser viewer = users.findByUsername("viewer").orElseThrow();
        viewer.setEnabled(false);
        users.save(viewer);
        mvc.perform(get("/api/projects").with(as(UserRole.VIEWER))).andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/login").with(csrf()).param("username", "viewer").param("password", PASSWORD))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void aRoleChangeAppliesWithoutNewLogin() throws Exception {
        AppUser viewer = users.findByUsername("viewer").orElseThrow();
        viewer.setRole(UserRole.MEMBER);
        users.save(viewer);
        mvc.perform(post("/api/projects").with(as(UserRole.VIEWER)).with(csrf()).contentType("application/json")
                .content("{\"name\":\"Ya puede\"}"))
            .andExpect(status().isCreated());
    }

    @Test
    void anyRoleCanChangeItsOwnPassword() throws Exception {
        mvc.perform(post("/auth/password").with(as(UserRole.VIEWER)).with(csrf()).contentType("application/json")
                .content("{\"currentPassword\":\"incorrecta\",\"newPassword\":\"una-clave-nueva-1\"}"))
            .andExpect(status().isForbidden());
        mvc.perform(post("/auth/password").with(as(UserRole.VIEWER)).with(csrf()).contentType("application/json")
                .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"corta\"}"))
            .andExpect(status().isBadRequest());
    }
}
