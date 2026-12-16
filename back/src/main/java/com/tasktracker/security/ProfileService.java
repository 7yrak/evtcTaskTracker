package com.tasktracker.security;

import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Perfiles y sus permisos. Reglas de jerarquía (las mismas valen para asignar un perfil a un usuario):
 * <ul>
 *   <li>OWNER siempre tiene todos los permisos, no se edita ni se borra y solo lo gestiona un usuario OWNER.</li>
 *   <li>Fuera de eso, se puede gestionar un perfil solo si el propio es un superconjunto estricto de sus permisos
 *       («superior»). Dos perfiles con los mismos permisos no se gestionan entre sí.</li>
 *   <li>Nadie otorga un permiso que no tiene.</li>
 *   <li>Los perfiles de sistema (OWNER, ADMIN, MEMBER, VIEWER) no se borran ni se renombran; solo se ajustan sus permisos
 *       (excepto OWNER).</li>
 * </ul>
 */
@Service
public class ProfileService {

    private static final Logger AUDIT = LoggerFactory.getLogger("audit.profiles");

    public record View(Long id, String code, String name, String description, boolean system, List<String> permissions,
                       long userCount, boolean assignable, boolean editable, boolean deletable, Instant updatedAt) {}

    private final AppProfileRepository profiles;
    private final AppUserRepository users;

    ProfileService(AppProfileRepository profiles, AppUserRepository users) {
        this.profiles = profiles;
        this.users = users;
    }

    /**
     * Garantiza que existan los cuatro perfiles de sistema (la migración V10 ya los crea en producción; esto cubre bases
     * nuevas sin Flyway) y que OWNER conserve todos los permisos aunque el catálogo haya crecido. Nunca pisa los permisos
     * ajustados de ADMIN, MEMBER o VIEWER.
     */
    @Transactional
    public void ensureSystemProfiles() {
        for (String code : List.of(AppProfile.OWNER, AppProfile.ADMIN, AppProfile.MEMBER, AppProfile.VIEWER)) {
            AppProfile p = profiles.findByCode(code).orElseGet(() -> {
                AppProfile created = new AppProfile();
                created.setCode(code);
                created.setName(ProfileDefaults.name(code));
                created.setDescription(ProfileDefaults.description(code));
                created.setSystem(true);
                created.setGrants(ProfileDefaults.of(code));
                return created;
            });
            if (p.isOwnerProfile() && !p.grants().equals(Permission.all())) {
                p.setGrants(Permission.all());
                p.setUpdatedAt(Instant.now());
            }
            profiles.save(p);
        }
    }

    @Transactional(readOnly = true)
    public List<View> list(String actorName) {
        AppUser actor = actor(actorName);
        return profiles.findAllByOrderByNameAsc().stream().map(p -> view(actor.getProfile(), p)).toList();
    }

    @Transactional(readOnly = true)
    public View get(String actorName, Long id) {
        return view(actor(actorName).getProfile(), find(id));
    }

    @Transactional
    public View create(String actorName, String name, String description, Set<String> permissionCodes) {
        AppUser actor = actor(actorName);
        String clean = cleanName(name);
        if (profiles.existsByNameIgnoreCase(clean)) throw conflict("Ya existe un perfil con ese nombre.");
        Set<Permission> grants = validate(permissionCodes);
        requireCanGrant(actor.getProfile(), grants);
        AppProfile p = new AppProfile();
        p.setCode(uniqueCode(clean));
        p.setName(clean);
        p.setDescription(cleanDescription(description));
        p.setSystem(false);
        p.setGrants(grants);
        p = profiles.save(p);
        AUDIT.info("perfil.creado actor={} perfil={} permisos={}", actor.getUsername(), p.getCode(), names(grants));
        return view(actor.getProfile(), p);
    }

    @Transactional
    public View update(String actorName, Long id, String name, String description, Set<String> permissionCodes) {
        AppUser actor = actor(actorName);
        AppProfile p = find(id);
        requireOutranks(actor.getProfile(), p, "No puedes modificar un perfil con permisos iguales o superiores a los tuyos.");
        if (p.isOwnerProfile()) throw conflict("El perfil Propietario siempre tiene todos los permisos y no se puede modificar.");
        Set<Permission> grants = validate(permissionCodes);
        requireCanGrant(actor.getProfile(), grants);
        Set<Permission> before = p.grants();
        if (!p.isSystem()) {
            String clean = cleanName(name);
            if (profiles.existsByNameIgnoreCaseAndIdNot(clean, p.getId())) throw conflict("Ya existe un perfil con ese nombre.");
            p.setName(clean);
            p.setDescription(cleanDescription(description));
        }
        p.setGrants(grants);
        p.setUpdatedAt(Instant.now());
        p = profiles.save(p);
        Set<Permission> added = EnumSet.noneOf(Permission.class), removed = EnumSet.noneOf(Permission.class);
        added.addAll(grants);
        added.removeAll(before);
        removed.addAll(before);
        removed.removeAll(grants);
        AUDIT.info("perfil.modificado actor={} perfil={} agregados={} quitados={}", actor.getUsername(), p.getCode(),
            names(added), names(removed));
        return view(actor.getProfile(), p);
    }

    @Transactional
    public void delete(String actorName, Long id) {
        AppUser actor = actor(actorName);
        AppProfile p = find(id);
        if (p.isSystem()) throw conflict("Los perfiles de sistema no se pueden eliminar.");
        requireOutranks(actor.getProfile(), p, "No puedes eliminar un perfil con permisos iguales o superiores a los tuyos.");
        long assigned = users.countByProfileId(p.getId());
        if (assigned > 0) {
            throw conflict("El perfil está asignado a " + assigned + (assigned == 1 ? " usuario" : " usuarios")
                + ". Cámbiales el perfil antes de eliminarlo.");
        }
        profiles.delete(p);
        AUDIT.info("perfil.eliminado actor={} perfil={}", actor.getUsername(), p.getCode());
    }

    // ---- reglas compartidas con UserAdminService -------------------------------------------------------------------

    /** ¿Puede {@code actor} gestionar a quien tiene {@code target} (editar/borrar usuarios, asignar o editar el perfil)? */
    static boolean outranks(AppProfile actor, AppProfile target) {
        if (actor.isOwnerProfile()) return true;
        if (target.isOwnerProfile()) return false;
        Set<Permission> mine = actor.grants();
        Set<Permission> theirs = target.grants();
        return mine.containsAll(theirs) && mine.size() > theirs.size();
    }

    static void requireOutranks(AppProfile actor, AppProfile target, String message) {
        if (!outranks(actor, target)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, message);
    }

    AppProfile profileFor(Long id) {
        return find(id);
    }

    AppUser actor(String name) {
        return users.findByUsername(name).filter(AppUser::isEnabled)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sesión inválida."));
    }

    // ---- internos --------------------------------------------------------------------------------------------------

    private View view(AppProfile actor, AppProfile p) {
        boolean outranks = outranks(actor, p);
        boolean canEditPermission = actor.grants().contains(Permission.PROFILES_EDIT);
        boolean canDeletePermission = actor.grants().contains(Permission.PROFILES_DELETE);
        long count = users.countByProfileId(p.getId());
        List<String> permissions = p.grants().stream().map(Permission::name).toList();
        return new View(p.getId(), p.getCode(), p.getName(), p.getDescription(), p.isSystem(), permissions, count,
            outranks, outranks && canEditPermission && !p.isOwnerProfile(),
            outranks && canDeletePermission && !p.isSystem() && count == 0, p.getUpdatedAt());
    }

    private AppProfile find(Long id) {
        return profiles.findById(id).orElseThrow(() -> new java.util.NoSuchElementException("Perfil no encontrado"));
    }

    /** Códigos válidos y coherentes: operar sobre un módulo exige poder verlo. */
    static Set<Permission> validate(Set<String> codes) {
        if (codes == null) throw new IllegalArgumentException("Faltan los permisos del perfil.");
        List<String> unknown = new ArrayList<>();
        Set<Permission> grants = EnumSet.noneOf(Permission.class);
        for (String code : codes) {
            try { grants.add(Permission.valueOf(code)); } catch (IllegalArgumentException e) { unknown.add(String.valueOf(code)); }
        }
        if (!unknown.isEmpty()) throw new IllegalArgumentException("Permisos desconocidos: " + String.join(", ", unknown) + ".");
        for (Permission p : grants) {
            p.viewOfModule().filter(v -> !grants.contains(v)).ifPresent(v -> {
                throw new IllegalArgumentException("«" + p.action.label + "» en " + p.module.label + " requiere también «"
                    + v.action.label + "» en ese módulo.");
            });
        }
        return grants;
    }

    private static void requireCanGrant(AppProfile actor, Set<Permission> grants) {
        Set<Permission> missing = EnumSet.noneOf(Permission.class);
        missing.addAll(grants);
        missing.removeAll(actor.grants());
        if (!missing.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "No puedes otorgar permisos que no tienes: " + names(missing) + ".");
        }
    }

    private static String names(Set<Permission> set) {
        return set.stream().map(Permission::name).collect(Collectors.joining(","));
    }

    private static String cleanName(String name) {
        String clean = name == null ? "" : name.trim().replaceAll("\\s+", " ");
        if (clean.length() < 2 || clean.length() > 60) throw new IllegalArgumentException("El nombre del perfil debe tener entre 2 y 60 caracteres.");
        return clean;
    }

    private static String cleanDescription(String description) {
        String clean = description == null ? "" : description.trim();
        if (clean.length() > 300) throw new IllegalArgumentException("La descripción admite hasta 300 caracteres.");
        return clean.isEmpty() ? null : clean;
    }

    /** Código estable e interno derivado del nombre inicial; no cambia si luego se renombra el perfil. */
    private String uniqueCode(String name) {
        String base = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
            .toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (base.isEmpty()) base = "PERFIL";
        base = "C_" + (base.length() > 30 ? base.substring(0, 30) : base); // prefijo: nunca choca con los de sistema
        String code = base;
        for (int i = 2; profiles.existsByCode(code); i++) code = base + "_" + i;
        return code;
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
