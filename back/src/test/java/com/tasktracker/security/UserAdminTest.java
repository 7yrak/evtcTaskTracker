package com.tasktracker.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:useradmin;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.jpa.show-sql=false"})
class UserAdminTest extends AuthTestSupport {

    @Autowired UserAdminService service;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;

    @BeforeEach
    void onlyTheBootstrapOwner() {
        users.findAll().stream().filter(u -> !u.getUsername().equals("owner")).forEach(users::delete);
        AppUser owner = users.findByUsername("owner").orElseThrow();
        owner.setRole(UserRole.OWNER);
        owner.setEnabled(true);
        users.save(owner);
    }

    private int status(Runnable action) {
        return assertThrows(ResponseStatusException.class, action::run).getStatusCode().value();
    }

    @Test
    void bootstrapCreatedTheOwnerFromTheEnvironment() {
        AppUser owner = users.findByUsername("owner").orElseThrow();
        assertEquals(UserRole.OWNER, owner.getRole());
        assertTrue(encoder.matches(PASSWORD, owner.getPasswordHash()));
    }

    @Test
    void createsUsersWithNormalizedNameAndHashedPassword() {
        var view = service.create("owner", " Ana.Perez ", "Ana Pérez", UserRole.MEMBER, "clave-larga-123");
        assertEquals("ana.perez", view.username());
        assertTrue(encoder.matches("clave-larga-123", users.findByUsername("ana.perez").orElseThrow().getPasswordHash()));
        assertEquals(409, status(() -> service.create("owner", "ANA.PEREZ", "Otra", UserRole.VIEWER, "clave-larga-123")));
    }

    @Test
    void rejectsWeakPasswordsAndBadNames() {
        assertThrows(IllegalArgumentException.class, () -> service.create("owner", "ana", "Ana", UserRole.MEMBER, "corta"));
        assertThrows(IllegalArgumentException.class, () -> service.create("owner", "ana", "Ana", UserRole.MEMBER, "a".repeat(73)));
        assertThrows(IllegalArgumentException.class, () -> service.create("owner", "a b", "Ana", UserRole.MEMBER, "clave-larga-123"));
    }

    @Test
    void anAdminOnlyManagesMembersAndViewers() {
        service.create("owner", "admin1", "Admin", UserRole.ADMIN, "clave-larga-123");
        assertEquals(403, status(() -> service.create("admin1", "otro-admin", "X", UserRole.ADMIN, "clave-larga-123")));
        assertEquals(403, status(() -> service.create("admin1", "otro-dueno", "X", UserRole.OWNER, "clave-larga-123")));
        var member = service.create("admin1", "bea", "Bea", UserRole.MEMBER, "clave-larga-123");
        service.update("admin1", member.id(), "Bea R.", UserRole.VIEWER, true);
        Long ownerId = users.findByUsername("owner").orElseThrow().getId();
        assertEquals(403, status(() -> service.resetPassword("admin1", ownerId, "clave-larga-456")));
        assertEquals(403, status(() -> service.delete("admin1", ownerId)));
    }

    @Test
    void theLastOwnerCannotBeDemotedDisabledOrDeleted() {
        Long ownerId = users.findByUsername("owner").orElseThrow().getId();
        assertEquals(409, status(() -> service.update("owner", ownerId, "Owner", UserRole.OWNER, false)));
        assertEquals(409, status(() -> service.update("owner", ownerId, "Owner", UserRole.ADMIN, true)));
        assertEquals(409, status(() -> service.delete("owner", ownerId)));
    }

    @Test
    void withTwoOwnersOneCanRemoveTheOther() {
        var second = service.create("owner", "dueno2", "Dueño 2", UserRole.OWNER, "clave-larga-123");
        service.delete("owner", second.id());
        assertEquals(1, users.countByRoleAndEnabledTrue(UserRole.OWNER));
    }

    @Test
    void nobodyChangesOwnRoleOrDeletesSelf() {
        service.create("owner", "dueno2", "Dueño 2", UserRole.OWNER, "clave-larga-123");
        Long id = users.findByUsername("dueno2").orElseThrow().getId();
        assertEquals(409, status(() -> service.update("dueno2", id, "D", UserRole.ADMIN, true)));
        assertEquals(409, status(() -> service.delete("dueno2", id)));
    }

    @Test
    void changingOwnPasswordNeedsTheCurrentOne() {
        assertEquals(403, status(() -> service.changeOwnPassword("owner", "equivocada", "nueva-clave-123")));
        service.changeOwnPassword("owner", PASSWORD, "nueva-clave-123");
        assertTrue(encoder.matches("nueva-clave-123", users.findByUsername("owner").orElseThrow().getPasswordHash()));
        service.changeOwnPassword("owner", "nueva-clave-123", PASSWORD);
    }
}
