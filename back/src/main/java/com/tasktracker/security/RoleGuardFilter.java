package com.tasktracker.security;

import java.io.IOException;
import java.util.Set;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

/**
 * Autorización por rol en cada llamada a la API. El rol y el estado (activo/desactivado) se leen de la base en cada
 * petición, de modo que cambiarlos o desactivar a alguien surte efecto de inmediato, sin esperar a que cierre sesión.
 * Detalle de permisos en {@code docs/roles.md}.
 */
final class RoleGuardFilter extends OncePerRequestFilter {

    /** Marca los 403 por rol: la sesión sigue válida y la interfaz no debe cerrarla. */
    static final String DENIED_HEADER = "X-TaskTracker-Denied";
    private static final Set<String> SAFE = Set.of("GET", "HEAD", "OPTIONS");

    private final AppUserRepository users;

    RoleGuardFilter(AppUserRepository users) {
        this.users = users;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = path(request);
        return !(path.startsWith("/api/") || path.equals("/auth/session") || path.equals("/auth/password"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            chain.doFilter(request, response); // sin identidad: el control de acceso responde 401
            return;
        }
        AppUser user = users.findByUsername(auth.getName()).filter(AppUser::isEnabled).orElse(null);
        if (user == null) {
            var session = request.getSession(false);
            if (session != null) session.invalidate();
            SecurityContextHolder.clearContext();
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        String path = path(request);
        if (path.startsWith("/api/") && !allowed(user.getRole(), request.getMethod(), path)) {
            deny(response, user.getRole());
            return;
        }
        chain.doFilter(request, response);
    }

    static boolean allowed(UserRole role, String method, String path) {
        path = normalize(path);
        if (path.equals("/api/users") || path.startsWith("/api/users/")) return role.canAdminister();
        return switch (role) {
            case OWNER, ADMIN -> true;
            case VIEWER -> SAFE.contains(method);
            case MEMBER -> !adminOnly(method, path);
        };
    }

    /**
     * Operaciones masivas, irreversibles o de administración del equipo: solo OWNER y ADMIN.
     * MEMBER sigue creando, editando y borrando tareas una a una, y puede editar varias a la vez.
     */
    static boolean adminOnly(String method, String path) {
        if (SAFE.contains(method)) return false;
        path = normalize(path);
        return switch (method) {
            case "DELETE" -> path.equals("/api/tasks") || path.matches("/api/projects/[^/]+") || path.startsWith("/api/members")
                || path.equals("/api/theme");
            case "POST" -> path.equals("/api/tasks/bulk-delete") || path.equals("/api/tasks/import/apply")
                || path.equals("/api/overtime/import/excel") || path.startsWith("/api/members") || path.equals("/api/theme");
            default -> path.startsWith("/api/members") || path.equals("/api/theme");
        };
    }

    private static String normalize(String path) {
        return path.endsWith("/") && path.length() > 1 ? path.substring(0, path.length() - 1) : path;
    }

    private static void deny(HttpServletResponse response, UserRole role) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setHeader(DENIED_HEADER, "role");
        response.setContentType("application/json;charset=UTF-8");
        String reason = role == UserRole.VIEWER
            ? "Tu rol es de solo lectura y no permite esta acción."
            : "Tu rol no permite esta acción. Pídesela a un administrador.";
        response.getWriter().write("{\"status\":403,\"error\":\"Forbidden\",\"message\":\"" + reason + "\"}");
    }

    /** Ruta decodificada, igual a la que usa Spring MVC para elegir el controlador (evita %2D y similares). */
    private static String path(HttpServletRequest request) {
        return UrlPathHelper.defaultInstance.getPathWithinApplication(request);
    }
}
