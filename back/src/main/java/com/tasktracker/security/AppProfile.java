package com.tasktracker.security;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Perfil de acceso: un nombre y el conjunto de permisos que otorga a quien lo tiene asignado. */
@Entity
@Table(name = "app_profiles")
@Getter
@Setter
@NoArgsConstructor
public class AppProfile {

    /** Códigos de los perfiles de sistema (los cuatro roles originales). No se pueden borrar ni cambiar de código. */
    public static final String OWNER = "OWNER", ADMIN = "ADMIN", MEMBER = "MEMBER", VIEWER = "VIEWER";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40, updatable = false)
    private String code;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(length = 300)
    private String description;

    @Column(name = "is_system", nullable = false, updatable = false)
    private boolean system;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "app_profile_permissions", joinColumns = @JoinColumn(name = "profile_id"))
    @Column(name = "permission", nullable = false, length = 40)
    private Set<String> permissionCodes = new HashSet<>();

    public Set<Permission> grants() {
        return Permission.parse(permissionCodes);
    }

    public void setGrants(Set<Permission> grants) {
        permissionCodes.clear();
        grants.forEach(p -> permissionCodes.add(p.name()));
    }

    public boolean isOwnerProfile() {
        return OWNER.equals(code);
    }
}
