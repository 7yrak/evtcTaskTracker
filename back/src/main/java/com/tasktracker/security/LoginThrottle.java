package com.tasktracker.security;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Freno a la fuerza bruta por nombre de usuario (existente o no, para no revelar cuáles existen).
 * Tras {@value #MAX_FAILURES} fallos seguidos ese usuario recibe 429 durante {@link #LOCK}; los demás siguen entrando.
 * Los fallos viejos (más de {@link #WINDOW}) no cuentan. El estado vive en memoria y se acota a {@value #MAX_TRACKED} nombres.
 */
public class LoginThrottle extends OncePerRequestFilter {

    static final int MAX_FAILURES = 5;
    static final Duration LOCK = Duration.ofMinutes(5);
    static final Duration WINDOW = Duration.ofMinutes(15);
    static final int MAX_TRACKED = 10_000;

    private record State(int failures, Instant last, Instant lockedUntil) {}

    private final Clock clock;
    private final Map<String, State> states = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, State> eldest) {
            return size() > MAX_TRACKED;
        }
    };

    public LoginThrottle() {
        this(Clock.systemUTC());
    }

    LoginThrottle(Clock clock) {
        this.clock = clock;
    }

    /** Normaliza el nombre como lo hace el login: sin espacios, en minúsculas y acotado. */
    static String key(String username) {
        String value = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        return value.length() > 64 ? value.substring(0, 64) : value;
    }

    synchronized void failed(String username) {
        String key = key(username);
        Instant now = clock.instant();
        State old = states.remove(key);
        int failures = old == null || now.isAfter(old.last().plus(WINDOW)) ? 1 : old.failures() + 1;
        Instant until = old == null ? Instant.EPOCH : old.lockedUntil();
        if (failures >= MAX_FAILURES) {
            until = now.plus(LOCK);
            failures = 0;
        }
        states.put(key, new State(failures, now, until));
    }

    synchronized void reset(String username) {
        states.remove(key(username));
    }

    synchronized void resetAll() {
        states.clear();
    }

    synchronized boolean locked(String username) {
        return secondsLocked(username) > 0;
    }

    private synchronized long secondsLocked(String username) {
        State state = states.get(key(username));
        if (state == null) return 0;
        Instant now = clock.instant();
        return now.isBefore(state.lockedUntil()) ? Duration.between(now, state.lockedUntil()).toSeconds() + 1 : 0;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !("POST".equals(request.getMethod()) && path.equals("/auth/login"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long wait = secondsLocked(request.getParameter("username"));
        if (wait > 0) {
            response.setHeader("Retry-After", String.valueOf(wait));
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            return;
        }
        chain.doFilter(request, response);
    }
}
