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
 * Autorización por permiso en cada llamada a la API. El perfil, sus permisos y el estado (activo/desactivado) se leen de
 * la base en cada petición, de modo que cambiar el perfil de alguien, editar los permisos de un perfil o desactivar a
 * una persona surte efecto de inmediato, sin esperar a que cierre sesión. Qué permiso exige cada ruta está en
 * {@link PermissionPolicy}; detalle en {@code docs/perfiles-y-permisos.md}.
 */
final class RoleGuardFilter extends OncePerRequestFilter {

    /** Marca los 403 por permiso: la sesión sigue válida y la interfaz no debe cerrarla. */
    static final String DENIED_HEADER = "X-TaskTracker-Denied";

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
        if (path.startsWith("/api/") && !allowed(user.getProfile().grants(), request.getMethod(), path)) {
            deny(response);
            return;
        }
        chain.doFilter(request, response);
    }

    /** Rutas sin mapear se rechazan: agregar un endpoint sin declarar su permiso nunca lo deja abierto. */
    static boolean allowed(Set<Permission> grants, String method, String path) {
        Set<Permission> required = PermissionPolicy.required(method, path);
        if (required == null) return false;
        return required.isEmpty() || required.stream().anyMatch(grants::contains);
    }

    private static void deny(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setHeader(DENIED_HEADER, "role");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"status\":403,\"error\":\"Forbidden\",\"message\":\"Tu perfil no permite esta acción. Pídesela a un administrador.\"}");
    }

    /** Ruta decodificada, igual a la que usa Spring MVC para elegir el controlador (evita %2D y similares). */
    private static String path(HttpServletRequest request) {
        return UrlPathHelper.defaultInstance.getPathWithinApplication(request);
    }
}
