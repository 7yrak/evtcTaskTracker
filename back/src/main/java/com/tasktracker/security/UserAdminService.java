package com.tasktracker.security;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Altas, cambios y bajas de usuarios con las reglas de jerarquía de {@link ProfileService#outranks}: solo se gestiona
 * (y solo se asigna) un perfil de permisos estrictamente menores que los propios, salvo un OWNER que gestiona a todos.
 * Nadie cambia su propio perfil ni se desactiva o borra a sí mismo, y siempre queda al menos un OWNER activo.
 */
@Service
public class UserAdminService {

    private static final Logger AUDIT = LoggerFactory.getLogger("audit.users");
    static final String USERNAME = "[a-z0-9._-]{3,40}";
    static final int MIN_PASSWORD = 10;
    static final int MAX_PASSWORD_BYTES = 72; // límite de BCrypt

    public record ProfileRef(Long id, String code, String name) {}

    /** {@code manageable}: si quien consulta puede editar, cambiar la clave o borrar a este usuario. */
    public record View(Long id, String username, String displayName, ProfileRef profile, boolean enabled,
                       Instant createdAt, Instant lastLoginAt, boolean manageable) {
        static View of(AppUser u, boolean manageable) {
            AppProfile p = u.getProfile();
            return new View(u.getId(), u.getUsername(), u.getDisplayName(), new ProfileRef(p.getId(), p.getCode(), p.getName()),
                u.isEnabled(), u.getCreatedAt(), u.getLastLoginAt(), manageable);
        }
    }

    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final ProfileService profiles;

    UserAdminService(AppUserRepository users, PasswordEncoder encoder, ProfileService profiles) {
        this.users = users;
        this.encoder = encoder;
        this.profiles = profiles;
    }

    @Transactional(readOnly = true)
    public List<View> list(String actorName) {
        AppProfile mine = actor(actorName).getProfile();
        return users.findAll().stream().sorted(java.util.Comparator.comparing(AppUser::getUsername))
            .map(u -> View.of(u, ProfileService.outranks(mine, u.getProfile()))).toList();
    }

    @Transactional
    public View create(String actorName, String username, String displayName, Long profileId, String password) {
        AppUser actor = actor(actorName);
        String name = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        if (!name.matches(USERNAME)) {
            throw new IllegalArgumentException("El usuario debe tener 3 a 40 caracteres: letras, números, punto, guion o guion bajo.");
        }
        AppProfile profile = assignable(actor, profileId);
        checkPassword(password, name);
        if (users.existsByUsername(name)) throw conflict("Ya existe un usuario con ese nombre.");
        AppUser user = new AppUser();
        user.setUsername(name);
        user.setDisplayName(displayName.trim());
        user.setProfile(profile);
        user.setPasswordHash(encoder.encode(password));
        user = users.save(user);
        AUDIT.info("usuario.creado actor={} usuario={} perfil={}", actor.getUsername(), name, profile.getCode());
        return View.of(user, true);
    }

    @Transactional
    public View update(String actorName, Long id, String displayName, Long profileId, boolean enabled) {
        AppUser actor = actor(actorName);
        AppUser target = target(id);
        requireManageable(actor, target);
        AppProfile profile = profileId.equals(target.getProfile().getId()) ? target.getProfile() : assignable(actor, profileId);
        boolean sameProfile = profile.getId().equals(target.getProfile().getId());
        if (actor.getId().equals(target.getId()) && (!sameProfile || !enabled)) {
            throw conflict("No puedes cambiar tu propio perfil ni desactivarte.");
        }
        boolean losesOwner = target.getProfile().isOwnerProfile() && target.isEnabled() && (!profile.isOwnerProfile() || !enabled);
        if (losesOwner) requireAnotherOwner();
        String before = target.getProfile().getCode();
        target.setDisplayName(displayName.trim());
        target.setProfile(profile);
        target.setEnabled(enabled);
        target = users.save(target);
        if (!sameProfile) {
            AUDIT.info("usuario.perfil actor={} usuario={} de={} a={}", actor.getUsername(), target.getUsername(), before, profile.getCode());
        }
        return View.of(target, true);
    }

    @Transactional
    public void resetPassword(String actorName, Long id, String newPassword) {
        AppUser actor = actor(actorName);
        AppUser target = target(id);
        requireManageable(actor, target);
        checkPassword(newPassword, target.getUsername());
        target.setPasswordHash(encoder.encode(newPassword));
        AUDIT.info("usuario.clave actor={} usuario={}", actor.getUsername(), target.getUsername());
    }

    @Transactional
    public void delete(String actorName, Long id) {
        AppUser actor = actor(actorName);
        AppUser target = target(id);
        requireManageable(actor, target);
        if (actor.getId().equals(target.getId())) throw conflict("No puedes borrar tu propio usuario.");
        if (target.getProfile().isOwnerProfile() && target.isEnabled()) requireAnotherOwner();
        users.delete(target);
        AUDIT.info("usuario.eliminado actor={} usuario={}", actor.getUsername(), target.getUsername());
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
        return profiles.actor(name);
    }

    private AppUser target(Long id) {
        return users.findById(id).orElseThrow(() -> new java.util.NoSuchElementException("Usuario no encontrado"));
    }

    private static void requireManageable(AppUser actor, AppUser target) {
        ProfileService.requireOutranks(actor.getProfile(), target.getProfile(),
            "Solo puedes gestionar usuarios cuyo perfil tiene menos permisos que el tuyo.");
    }

    private AppProfile assignable(AppUser actor, Long profileId) {
        AppProfile profile = profiles.profileFor(profileId);
        ProfileService.requireOutranks(actor.getProfile(), profile,
            "Solo puedes asignar perfiles con menos permisos que el tuyo.");
        return profile;
    }

    private void requireAnotherOwner() {
        if (users.countByProfileCodeAndEnabledTrue(AppProfile.OWNER) <= 1) throw conflict("Debe quedar al menos un propietario activo.");
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
