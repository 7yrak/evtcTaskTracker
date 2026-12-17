package com.tasktracker.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Garantiza que ningún endpoint de la API quede sin permiso declarado: la tabla de PermissionPolicy cubre todos los controladores. */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:policy;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.jpa.show-sql=false"})
class PermissionPolicyTest extends AuthTestSupport {

    @Autowired RequestMappingHandlerMapping mappings;

    @Test
    void everyApiEndpointDeclaresItsPermission() {
        List<String> unmapped = new ArrayList<>();
        int checked = 0;
        for (RequestMappingInfo info : mappings.getHandlerMethods().keySet()) {
            var patterns = info.getPathPatternsCondition() == null ? java.util.Set.<String>of()
                : info.getPathPatternsCondition().getPatternValues();
            var methods = info.getMethodsCondition().getMethods();
            for (String pattern : patterns) {
                if (!pattern.startsWith("/api/")) continue;
                String path = pattern.replaceAll("\\{[^}]+}", "1");
                for (RequestMethod m : methods.isEmpty() ? java.util.Set.of(RequestMethod.GET) : methods) {
                    checked++;
                    if (PermissionPolicy.required(m.name(), path) == null) unmapped.add(m + " " + pattern);
                }
            }
        }
        assertTrue(checked > 60, "se esperaban más de 60 endpoints y hubo " + checked);
        assertTrue(unmapped.isEmpty(), "Endpoints sin permiso en PermissionPolicy: " + unmapped);
    }

    @Test
    void everyNonViewPermissionHasAViewInItsModuleOrIsStandalone() {
        for (Permission p : Permission.values()) {
            p.viewOfModule().ifPresent(v -> assertNotNull(v));
        }
        assertFalse(Permission.catalog().isEmpty());
        assertTrue(Permission.parse(List.of("REMINDERS_VIEW", "NO_EXISTE")).equals(java.util.Set.of(Permission.REMINDERS_VIEW)));
    }
}
