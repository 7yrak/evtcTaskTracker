package com.tasktracker.security;

import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Primer arranque: si no existe ningún usuario se crea el OWNER con {@code TASKTRACKER_USER} y
 * {@code TASKTRACKER_PASSWORD_HASH} (hash BCrypt, nunca la clave en claro). Con usuarios ya creados las variables se ignoran.
 */
@Component
class OwnerBootstrap implements ApplicationRunner {

    private static final String BCRYPT = "\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53}";

    private final AppUserRepository users;
    private final AppProfileRepository profiles;
    private final ProfileService profileService;
    private final String username;
    private final String passwordHash;

    OwnerBootstrap(AppUserRepository users, AppProfileRepository profiles, ProfileService profileService,
                   @Value("${tasktracker.auth.username:}") String username,
                   @Value("${tasktracker.auth.password-hash:}") String passwordHash) {
        this.users = users;
        this.profiles = profiles;
        this.profileService = profileService;
        this.username = username;
        this.passwordHash = passwordHash;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        profileService.ensureSystemProfiles();
        if (users.count() > 0) return;
        String name = username.trim().toLowerCase(Locale.ROOT);
        if (!name.matches(UserAdminService.USERNAME) || !passwordHash.matches(BCRYPT)) {
            throw new IllegalStateException("No hay usuarios. Configura TASKTRACKER_USER (3 a 40 caracteres: letras, "
                + "números, punto, guion) y TASKTRACKER_PASSWORD_HASH (hash BCrypt) para crear el propietario inicial.");
        }
        AppUser owner = new AppUser();
        owner.setUsername(name);
        owner.setDisplayName(username.trim());
        owner.setPasswordHash(passwordHash);
        owner.setProfile(profiles.findByCode(AppProfile.OWNER).orElseThrow());
        users.save(owner);
    }
}
