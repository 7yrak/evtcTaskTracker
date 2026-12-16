package com.tasktracker.config;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.tasktracker.security.AppUser;
import com.tasktracker.security.AppUserRepository;
import com.tasktracker.security.AuthTestSupport;
import com.tasktracker.security.UserRole;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:themeapi;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.jpa.show-sql=false"})
@AutoConfigureMockMvc
class ThemeApiTest extends AuthTestSupport {
    @Autowired MockMvc mvc;
    @Autowired DataSource source;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;

    @BeforeEach void schema() {
        new ResourceDatabasePopulator(new FileSystemResource("src/main/resources/db/migration/V9__tema_colores.sql")).execute(source);
        for (UserRole role : UserRole.values()) {
            String name = role.name().toLowerCase();
            if (users.existsByUsername(name)) continue;
            AppUser u = new AppUser();
            u.setUsername(name); u.setDisplayName(name); u.setRole(role); u.setPasswordHash(encoder.encode(PASSWORD));
            users.save(u);
        }
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor as(String role) {
        return user(role.toLowerCase()).roles(role);
    }

    @Test void adminSavesNormalizesReadsAndResets() throws Exception {
        mvc.perform(put("/api/theme").with(as("ADMIN")).with(csrf()).contentType("application/json")
                .content("{\"accent\":\"#0a5f3c\",\"overload\":\"#B91C1C\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.accent").value("#0A5F3C"));
        mvc.perform(get("/api/theme").with(as("VIEWER"))).andExpect(status().isOk())
            .andExpect(jsonPath("$.overload").value("#B91C1C")).andExpect(jsonPath("$.accent").value("#0A5F3C"));
        // Reemplaza el conjunto completo.
        mvc.perform(put("/api/theme").with(as("OWNER")).with(csrf()).contentType("application/json").content("{\"red\":\"#CC0000\"}"))
            .andExpect(status().isOk());
        mvc.perform(get("/api/theme").with(as("MEMBER"))).andExpect(jsonPath("$.accent").doesNotExist())
            .andExpect(jsonPath("$.red").value("#CC0000"));
        mvc.perform(delete("/api/theme").with(as("ADMIN")).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/theme").with(as("ADMIN"))).andExpect(content().json("{}"));
    }

    @Test void rejectsInvalidTokensAndValuesWithoutSavingAnything() throws Exception {
        for (String body : new String[]{"{\"nope\":\"#112233\"}", "{\"accent\":\"red\"}", "{\"accent\":\"#12345\"}",
                "{\"accent\":\"url(x)\"}", "{\"accent\":null}"})
            mvc.perform(put("/api/theme").with(as("ADMIN")).with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/theme").with(as("ADMIN"))).andExpect(content().json("{}"));
    }

    @Test void onlyOwnerAndAdminCanWrite() throws Exception {
        for (String role : new String[]{"MEMBER", "VIEWER"}) {
            mvc.perform(put("/api/theme").with(as(role)).with(csrf()).contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
            mvc.perform(delete("/api/theme").with(as(role)).with(csrf())).andExpect(status().isForbidden());
        }
    }
}
