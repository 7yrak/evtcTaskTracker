package com.tasktracker.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.savedrequest.NullRequestCache;

/**
 * Acceso local con usuarios propios (tabla {@code app_users}, hashes BCrypt) y roles OWNER/ADMIN/MEMBER/VIEWER.
 * Sin proveedores de identidad externos. La API privada exige sesión (cookie HttpOnly) y CSRF; el login tiene freno
 * por usuario ({@link LoginThrottle}) y cada llamada pasa por {@link RoleGuardFilter}.
 */
@Configuration
public class LocalSecurity {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    LoginThrottle loginThrottle() {
        return new LoginThrottle();
    }

    @Bean
    SecurityFilterChain securityChain(HttpSecurity http, LoginThrottle throttle, AppUserRepository users,
                                      UserAdminService admin) throws Exception {
        http.authorizeHttpRequests(a -> a
            // El reenvío interno a /error no lleva la identidad del portal: sin esto, cualquier rechazo (409, 400, 404)
            // llegaba al navegador como 401 y lo mandaba a iniciar sesión. Pedir /error directamente sigue exigiendo acceso.
            .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
            .requestMatchers("/", "/index.html", "/*.js", "/*.css", "/*.ico", "/*.svg", "/assets/**",
                "/dashboard", "/projects", "/tasks", "/overtime", "/team", "/reminders", "/acceso",
                "/auth/csrf", "/auth/login").permitAll()
            .anyRequest().authenticated());
        http.csrf(c -> c.csrfTokenRepository(new HttpSessionCsrfTokenRepository())
            .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()));
        http.httpBasic(AbstractHttpConfigurer::disable);
        http.requestCache(c -> c.requestCache(new NullRequestCache()));
        http.formLogin(f -> f
            .loginPage("/acceso")
            .loginProcessingUrl("/auth/login")
            .successHandler((request, response, auth) -> {
                throttle.reset(request.getParameter("username"));
                admin.touchLogin(auth.getName());
                response.setStatus(HttpStatus.NO_CONTENT.value());
            })
            .failureHandler((request, response, error) -> {
                throttle.failed(request.getParameter("username"));
                response.setStatus(HttpStatus.UNAUTHORIZED.value());
            }));
        http.logout(l -> l.logoutUrl("/auth/logout")
            .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)));
        http.exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
        http.addFilterBefore(throttle, UsernamePasswordAuthenticationFilter.class);
        http.addFilterBefore(new RoleGuardFilter(users), org.springframework.security.web.access.intercept.AuthorizationFilter.class);
        return http.build();
    }
}
