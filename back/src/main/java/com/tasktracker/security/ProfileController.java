package com.tasktracker.security;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Administración de perfiles. {@link RoleGuardFilter} exige el permiso de cada operación (ver {@link PermissionPolicy}). */
@RestController
@RequestMapping("/api/profiles")
public class ProfileController {

    public record ProfileRequest(@NotBlank @Size(max = 60) String name, @Size(max = 300) String description,
                                 @NotNull Set<@NotBlank @Size(max = 40) String> permissions) {}

    public record Catalog(List<Permission.ModuleView> modules) {}

    private final ProfileService service;

    ProfileController(ProfileService service) {
        this.service = service;
    }

    @GetMapping
    public List<ProfileService.View> list(Principal actor) {
        return service.list(actor.getName());
    }

    /** Módulos y acciones disponibles: la interfaz arma la matriz con esto, sin copiar el catálogo. */
    @GetMapping("/catalog")
    public Catalog catalog() {
        return new Catalog(Permission.catalog());
    }

    @GetMapping("/{id}")
    public ProfileService.View get(Principal actor, @PathVariable Long id) {
        return service.get(actor.getName(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProfileService.View create(Principal actor, @Valid @RequestBody ProfileRequest req) {
        return service.create(actor.getName(), req.name(), req.description(), req.permissions());
    }

    @PutMapping("/{id}")
    public ProfileService.View update(Principal actor, @PathVariable Long id, @Valid @RequestBody ProfileRequest req) {
        return service.update(actor.getName(), id, req.name(), req.description(), req.permissions());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Principal actor, @PathVariable Long id) {
        service.delete(actor.getName(), id);
    }
}
