package com.tasktracker.security;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Administración de usuarios. {@link RoleGuardFilter} exige el permiso de cada operación (USERS_*); las reglas de jerarquía viven en el servicio. */
@RestController
@RequestMapping("/api/users")
public class UserController {

    public record CreateRequest(@NotBlank @Size(max = 40) String username, @NotBlank @Size(max = 120) String displayName,
                                @NotNull Long profileId, @NotBlank @Size(max = 200) String password) {}

    public record UpdateRequest(@NotBlank @Size(max = 120) String displayName, @NotNull Long profileId, boolean enabled) {}

    public record PasswordRequest(@NotBlank @Size(max = 200) String newPassword) {}

    private final UserAdminService service;

    UserController(UserAdminService service) {
        this.service = service;
    }

    @GetMapping
    public List<UserAdminService.View> list(Principal actor) {
        return service.list(actor.getName());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserAdminService.View create(Principal actor, @Valid @RequestBody CreateRequest req) {
        return service.create(actor.getName(), req.username(), req.displayName(), req.profileId(), req.password());
    }

    @PutMapping("/{id}")
    public UserAdminService.View update(Principal actor, @PathVariable Long id, @Valid @RequestBody UpdateRequest req) {
        return service.update(actor.getName(), id, req.displayName(), req.profileId(), req.enabled());
    }

    @PostMapping("/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(Principal actor, @PathVariable Long id, @Valid @RequestBody PasswordRequest req) {
        service.resetPassword(actor.getName(), id, req.newPassword());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Principal actor, @PathVariable Long id) {
        service.delete(actor.getName(), id);
    }
}
