package com.tasktracker.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

/** Perfiles: reglas de jerarquía, validación, efecto inmediato y pruebas negativas de autorización. */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:profileadmin;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.jpa.show-sql=false"})
@AutoConfigureMockMvc
class ProfileAdminTest extends AuthTestSupport {

    @Autowired MockMvc mvc;
    @Autowired ProfileService profiles;
    @Autowired UserAdminService userAdmin;
    @Autowired AppProfileRepository profileRepo;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;

    /** Gestor: administra perfiles y usuarios, pero solo puede ver tareas. */
    private Long gestorId;

    @BeforeEach
    void seed() {
        seedSystemUsers(users, profileRepo, encoder);
        users.findAll().stream().filter(u -> !List.of("owner", "admin", "member", "viewer").contains(u.getUsername())).forEach(users::delete);
        profileRepo.findAll().stream().filter(p -> !p.isSystem()).forEach(profileRepo::delete);
        gestorId = profiles.create("owner", "Gestor", "Administra perfiles y usuarios",
            Set.of("REMINDERS_VIEW", "PROFILES_VIEW", "PROFILES_CREATE", "PROFILES_EDIT", "PROFILES_DELETE",
                "USERS_VIEW", "USERS_CREATE", "USERS_EDIT")).id();
        userAdmin.create("owner", "gestor", "Gestor", profileRepo.findByCode("MEMBER").orElseThrow().getId(), "clave-larga-123");
        AppUser g = users.findByUsername("gestor").orElseThrow();
        g.setProfile(profileRepo.findById(gestorId).orElseThrow());
        users.save(g);
    }

    private static RequestPostProcessor as(String username) {
        return user(username);
    }

    private int codeOf(Runnable action) {
        return org.junit.jupiter.api.Assertions.assertThrows(ResponseStatusException.class, action::run).getStatusCode().value();
    }

    private Long id(String code) { return profileRepo.findByCode(code).orElseThrow().getId(); }

    @Test
    void systemProfilesExistWithFactoryPermissionsAndOwnerHasEverything() {
        for (String code : List.of("OWNER", "ADMIN", "MEMBER", "VIEWER")) {
            AppProfile p = profileRepo.findByCode(code).orElseThrow();
            assertTrue(p.isSystem());
        }
        assertEquals(Permission.all(), profileRepo.findByCode("OWNER").orElseThrow().grants());
        assertEquals(ProfileDefaults.of("MEMBER"), profileRepo.findByCode("MEMBER").orElseThrow().grants());
        assertEquals(ProfileDefaults.of("VIEWER"), profileRepo.findByCode("VIEWER").orElseThrow().grants());
    }

    @Test
    void validatesNamesPermissionsAndDependencies() {
        assertEquals(409, codeOf(() -> profiles.create("owner", " gestor ", null, Set.of("REMINDERS_VIEW"))));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
            () -> profiles.create("owner", "X", null, Set.of("REMINDERS_VIEW")));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
            () -> profiles.create("owner", "Raro", null, Set.of("NO_EXISTE")));
        var e = org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
            () -> profiles.create("owner", "Sin ver", null, Set.of("REMINDERS_EDIT")));
        assertTrue(e.getMessage().contains("requiere"));
    }

    @Test
    void nobodyGrantsAPermissionTheyLack() {
        assertEquals(403, codeOf(() -> profiles.create("gestor", "Con edición", null, Set.of("REMINDERS_VIEW", "REMINDERS_EDIT"))));
        var ok = profiles.create("gestor", "Solo ver recordatorios", null, Set.of("REMINDERS_VIEW"));
        assertEquals(List.of("REMINDERS_VIEW"), ok.permissions());
    }

    @Test
    void aProfileCannotEditSuperiorEqualOrItsOwnProfile() {
        Set<String> viewReminders = Set.of("REMINDERS_VIEW");
        assertEquals(409, codeOf(() -> profiles.update("owner", id("OWNER"), "x", null, Set.of("REMINDERS_VIEW"))));
        assertEquals(403, codeOf(() -> profiles.update("gestor", id("ADMIN"), "x", null, viewReminders)));
        assertEquals(403, codeOf(() -> profiles.update("gestor", id("MEMBER"), "x", null, viewReminders)));
        assertEquals(403, codeOf(() -> profiles.update("gestor", gestorId, "Gestor", null, viewReminders)));
        assertEquals(403, codeOf(() -> profiles.delete("gestor", gestorId)));
        // El administrador de fábrica tampoco edita el perfil Administrador (igual a sí mismo) ni Propietario.
        assertEquals(403, codeOf(() -> profiles.update("admin", id("ADMIN"), "x", null, viewReminders)));
        assertEquals(403, codeOf(() -> profiles.update("admin", id("OWNER"), "x", null, viewReminders)));
        // Sí edita uno de menor alcance.
        var edited = profiles.update("admin", id("VIEWER"), "ignorado", null, Set.of("REMINDERS_VIEW", "PROJECTS_VIEW"));
        assertEquals("Solo lectura", edited.name());
        assertEquals(2, edited.permissions().size());
        profiles.update("owner", id("VIEWER"), "x", null, ProfileDefaults.of("VIEWER").stream().map(Permission::name).collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void usersCanOnlyReceiveStrictlyLowerProfiles() {
        Long viewReminders = profiles.create("gestor", "Mirón", null, Set.of("REMINDERS_VIEW")).id();
        assertEquals(403, codeOf(() -> userAdmin.create("gestor", "uno", "Uno", gestorId, "clave-larga-123")));
        assertEquals(403, codeOf(() -> userAdmin.create("gestor", "dos", "Dos", id("MEMBER"), "clave-larga-123")));
        assertEquals(403, codeOf(() -> userAdmin.create("admin", "tres", "Tres", id("ADMIN"), "clave-larga-123")));
        assertEquals(403, codeOf(() -> userAdmin.create("admin", "cuatro", "Cuatro", id("OWNER"), "clave-larga-123")));
        var created = userAdmin.create("gestor", "miron", "Mirón", viewReminders, "clave-larga-123");
        assertEquals("Mirón", created.profile().name());
        assertEquals(403, codeOf(() -> userAdmin.update("gestor", users.findByUsername("member").orElseThrow().getId(), "M", viewReminders, true)));
        assertEquals(403, codeOf(() -> userAdmin.resetPassword("gestor", users.findByUsername("admin").orElseThrow().getId(), "clave-larga-456")));
    }

    @Test
    void deletingProfilesRespectsSystemAndAssignment() {
        Long mid = profiles.create("owner", "Temporal", null, Set.of("REMINDERS_VIEW")).id();
        userAdmin.create("owner", "temp", "Temp", mid, "clave-larga-123");
        assertEquals(409, codeOf(() -> profiles.delete("owner", mid)));
        assertEquals(409, codeOf(() -> profiles.delete("owner", id("MEMBER"))));
        assertEquals(409, codeOf(() -> profiles.delete("owner", id("OWNER"))));
        userAdmin.delete("owner", users.findByUsername("temp").orElseThrow().getId());
        profiles.delete("owner", mid);
        assertFalse(profileRepo.existsById(mid));
    }

    @Test
    void editingPermissionsTakesEffectOnTheNextCall() throws Exception {
        Long id = profiles.create("owner", "Operador", null, Set.of("PROJECTS_VIEW", "PROJECTS_CREATE")).id();
        userAdmin.create("owner", "oper", "Oper", id, "clave-larga-123");
        String body = "{\"name\":\"P\"}";
        mvc.perform(post("/api/projects").with(as("oper")).with(csrf()).contentType("application/json").content(body))
            .andExpect(status().isCreated());
        profiles.update("owner", id, "Operador", null, Set.of("PROJECTS_VIEW"));
        mvc.perform(post("/api/projects").with(as("oper")).with(csrf()).contentType("application/json").content(body))
            .andExpect(status().isForbidden()).andExpect(header().string("X-TaskTracker-Denied", "role"));
        mvc.perform(get("/api/projects").with(as("oper"))).andExpect(status().isOk());
        mvc.perform(get("/api/reminders").with(as("oper"))).andExpect(status().isForbidden());
    }

    @Test
    void profileEndpointsEnforcePermissionsNotJustHiddenButtons() throws Exception {
        String body = "{\"name\":\"Hack\",\"permissions\":[\"REMINDERS_VIEW\"]}";
        for (String who : List.of("member", "viewer")) {
            mvc.perform(get("/api/profiles").with(as(who))).andExpect(status().isForbidden());
            mvc.perform(post("/api/profiles").with(as(who)).with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isForbidden());
            mvc.perform(put("/api/profiles/" + id("MEMBER")).with(as(who)).with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isForbidden());
            mvc.perform(delete("/api/profiles/" + gestorId).with(as(who)).with(csrf())).andExpect(status().isForbidden());
            mvc.perform(get("/api/users").with(as(who))).andExpect(status().isForbidden());
        }
        // Gestor (sin PROFILES de superiores): intenta escalar a Propietario por la API.
        mvc.perform(put("/api/profiles/" + id("ADMIN")).with(as("gestor")).with(csrf()).contentType("application/json").content(body))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/profiles").with(as("gestor")).with(csrf()).contentType("application/json")
                .content("{\"name\":\"Escalada\",\"permissions\":[\"REMINDERS_VIEW\",\"REMINDERS_DELETE\"]}"))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/users").with(as("gestor")).with(csrf()).contentType("application/json")
                .content("{\"username\":\"intruso\",\"displayName\":\"I\",\"profileId\":" + id("OWNER") + ",\"password\":\"clave-larga-123\"}"))
            .andExpect(status().isForbidden());
        // Sin permiso de crear usuarios pero con USERS_VIEW no se lista el catálogo de perfiles a crear.
        mvc.perform(get("/api/profiles").with(as("gestor"))).andExpect(status().isOk())
            .andExpect(jsonPath("$[?(@.code=='OWNER')].assignable").value(false))
            .andExpect(jsonPath("$[?(@.name=='Gestor')].editable").value(false));
        mvc.perform(get("/api/profiles/catalog").with(as("owner"))).andExpect(status().isOk())
            .andExpect(jsonPath("$.modules[0].module").value("PROJECTS"));
        // Creación válida por API.
        mvc.perform(post("/api/profiles").with(as("gestor")).with(csrf()).contentType("application/json")
                .content("{\"name\":\"Lector de recordatorios\",\"permissions\":[\"REMINDERS_VIEW\"]}"))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.system").value(false));
    }

    @Test
    void usersWithOnlyUserCreationCanReadProfilesForTheSelector() throws Exception {
        Long id = profiles.create("owner", "Altas", null, Set.of("USERS_VIEW", "USERS_CREATE")).id();
        userAdmin.create("owner", "altas", "Altas", id, "clave-larga-123");
        mvc.perform(get("/api/profiles").with(as("altas"))).andExpect(status().isOk());
        mvc.perform(post("/api/profiles").with(as("altas")).with(csrf()).contentType("application/json")
                .content("{\"name\":\"Otro\",\"permissions\":[\"USERS_VIEW\"]}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void sessionExposesProfileAndPermissions() throws Exception {
        mvc.perform(get("/auth/session").with(as("viewer"))).andExpect(status().isOk())
            .andExpect(jsonPath("$.profile.code").value("VIEWER")).andExpect(jsonPath("$.role").value("VIEWER"))
            .andExpect(jsonPath("$.permissions[?(@=='REMINDERS_VIEW')]").exists())
            .andExpect(jsonPath("$.permissions[?(@=='REMINDERS_EDIT')]").doesNotExist());
    }
}
