package com.tasktracker.security;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Base de las pruebas de API: perfil de prueba con un propietario y su hash BCrypt generado al vuelo. */
@ActiveProfiles("test")
public abstract class AuthTestSupport {

    public static final String PASSWORD = "clave-de-prueba";

    @DynamicPropertySource
    static void credentials(DynamicPropertyRegistry registry) {
        registry.add("tasktracker.auth.password-hash", () -> new BCryptPasswordEncoder().encode(PASSWORD));
    }

    /** Un usuario por perfil de sistema (owner, admin, member, viewer), con la clave de prueba. Idempotente. */
    public static void seedSystemUsers(AppUserRepository users, AppProfileRepository profiles, PasswordEncoder encoder) {
        for (String code : new String[]{AppProfile.OWNER, AppProfile.ADMIN, AppProfile.MEMBER, AppProfile.VIEWER}) {
            String name = code.toLowerCase();
            if (users.existsByUsername(name)) continue;
            AppUser u = new AppUser();
            u.setUsername(name);
            u.setDisplayName(name);
            u.setProfile(profiles.findByCode(code).orElseThrow());
            u.setPasswordHash(encoder.encode(PASSWORD));
            users.save(u);
        }
    }

    protected RequestPostProcessor owner() {
        return SecurityMockMvcRequestPostProcessors.user("owner").roles("OWNER");
    }
}
