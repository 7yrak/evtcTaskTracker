package com.tasktracker.security;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Altas, cambios y bajas de usuarios con las reglas de jerarquía: un ADMIN solo gestiona MEMBER y VIEWER, nadie cambia
 * su propio rol ni se desactiva o borra a sí mismo, y siempre queda al menos un OWNER activo.
 */
@Service
public class UserAdminService {

    static final String USERNAME = "[a-z0-9._-]{3,40}";
    static final int MIN_PASSWORD = 10;
    static final int MAX_PASSWORD_BYTES = 72; // límite de BCrypt

    public record View(Long id, String username, String displayName, UserRole role, boolean enabled,
                       Instant createdAt, Instant lastLoginAt) {
        static View of(AppUser u) {
            return new View(u.getId(), u.getUsername(), u.getDisplayName(), u.getRole(), u.isEnabled(),
                u.getCreatedAt(), u.getLastLoginAt());
        }
    }

    private final AppUserRepository users;
    private final PasswordEncoder encoder;

    UserAdminService(AppUserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @Transactional(readOnly = true)
    public List<View> list() {
        return users.findAll().stream().sorted(java.util.Comparator.comparing(AppUser::getUsername)).map(View::of).toList();
    }

    @Transactional
    public View create(String actorName, String username, String displayName, UserRole role, String password) {
        AppUser actor = actor(actorName);
        String name = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        if (!name.matches(USERNAME)) {
            throw new IllegalArgumentException("El usuario debe tener 3 a 40 caracteres: letras, números, punto, guion o guion bajo.");
        }
        requireManageable(actor, role);
        checkPassword(password, name);
        if (users.existsByUsername(name)) throw conflict("Ya existe un usuario con ese nombre.");
        AppUser user = new AppUser();
        user.setUsername(name);
        user.setDisplayName(displayName.trim());
        user.setRole(role);
        user.setPasswordHash(encoder.encode(password));
        return View.of(users.save(user));
    }

    @Transactional
    public View update(String actorName, Long id, String displayName, UserRole role, boolean enabled) {
        AppUser actor = actor(actorName);
        AppUser target = target(id);
        requireManageable(actor, target.getRole());
        requireManageable(actor, role);
        if (actor.getId().equals(target.getId()) && (role != target.getRole() || !enabled)) {
            throw conflict("No puedes cambiar tu propio rol ni desactivarte.");
        }
        boolean losesOwner = target.getRole() == UserRole.OWNER && target.isEnabled() && (role != UserRole.OWNER || !enabled);
        if (losesOwner) requireAnotherOwner();
        target.setDisplayName(displayName.trim());
        target.setRole(role);
        target.setEnabled(enabled);
        return View.of(users.save(target));
    }

    @Transactional
    public void resetPassword(String actorName, Long id, String newPassword) {
        AppUser actor = actor(actorName);
        AppUser target = target(id);
        requireManageable(actor, target.getRole());
        checkPassword(newPassword, target.getUsername());
        target.setPasswordHash(encoder.encode(newPassword));
    }

    @Transactional
    public void delete(String actorName, Long id) {
        AppUser actor = actor(actorName);
        AppUser target = target(id);
        requireManageable(actor, target.getRole());
        if (actor.getId().equals(target.getId())) throw conflict("No puedes borrar tu propio usuario.");
        if (target.getRole() == UserRole.OWNER && target.isEnabled()) requireAnotherOwner();
        users.delete(target);
    }

    /** Cambio de la propia clave: exige la actual. */
    @Transactional
    public void changeOwnPassword(String actorName, String current, String next) {
        AppUser user = actor(actorName);
        if (current == null || !encoder.matches(current, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "La contraseña actual no coincide.");
        }
        checkPassword(next, user.getUsername());
        user.setPasswordHash(encoder.encode(next));
    }

    @Transactional
    public void touchLogin(String username) {
        users.findByUsername(username).ifPresent(u -> u.setLastLoginAt(Instant.now()));
    }

    static void checkPassword(String password, String username) {
        if (password == null || password.length() < MIN_PASSWORD) {
            throw new IllegalArgumentException("La contraseña debe tener al menos " + MIN_PASSWORD + " caracteres.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new IllegalArgumentException("La contraseña es demasiado larga (máximo " + MAX_PASSWORD_BYTES + " bytes).");
        }
        if (password.equalsIgnoreCase(username)) {
            throw new IllegalArgumentException("La contraseña no puede ser igual al usuario.");
        }
    }

    private AppUser actor(String name) {
        return users.findByUsername(name).filter(AppUser::isEnabled)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sesión inválida."));
    }

    private AppUser target(Long id) {
        return users.findById(id).orElseThrow(() -> new java.util.NoSuchElementException("Usuario no encontrado"));
    }

    /** OWNER gestiona cualquier rol; ADMIN solo MEMBER y VIEWER. */
    private static void requireManageable(AppUser actor, UserRole role) {
        if (actor.getRole() == UserRole.OWNER) return;
        if (role == UserRole.OWNER || role == UserRole.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo un propietario puede gestionar propietarios y administradores.");
        }
    }

    private void requireAnotherOwner() {
        if (users.countByRoleAndEnabledTrue(UserRole.OWNER) <= 1) throw conflict("Debe quedar al menos un propietario activo.");
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
