package com.tasktracker.security;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
public class SessionController {

    public record PasswordChange(@NotBlank @Size(max = 200) String currentPassword, @NotBlank @Size(max = 200) String newPassword) {}

    private final AppUserRepository users;
    private final UserAdminService admin;

    SessionController(AppUserRepository users, UserAdminService admin) {
        this.users = users;
        this.admin = admin;
    }

    @GetMapping("/auth/csrf")
    Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
    }

    /** Requiere sesión: sin ella el filtro responde 401 y el front muestra el login. */
    @GetMapping("/auth/session")
    Map<String, Object> session(Principal principal) {
        AppUser user = users.findByUsername(principal.getName()).orElseThrow();
        AppProfile profile = user.getProfile();
        var permissions = profile.grants().stream().map(Permission::name).toList();
        // "role" se conserva con el código del perfil por compatibilidad con interfaces anteriores.
        return Map.of("username", user.getUsername(), "displayName", user.getDisplayName(), "role", profile.getCode(),
            "profile", Map.of("id", profile.getId(), "code", profile.getCode(), "name", profile.getName()),
            "permissions", permissions);
    }

    /** Cambio de la propia clave (cualquier rol). */
    @PostMapping("/auth/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePassword(Principal principal, @Valid @RequestBody PasswordChange req) {
        admin.changeOwnPassword(principal.getName(), req.currentPassword(), req.newPassword());
    }
}
