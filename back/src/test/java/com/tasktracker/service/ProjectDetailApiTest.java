package com.tasktracker.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tasktracker.model.*;
import com.tasktracker.repository.*;
import com.tasktracker.dto.OvertimeRequest;
import com.tasktracker.security.AuthTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:projectBulk;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=", "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect", "spring.jpa.show-sql=false"})
@AutoConfigureMockMvc
class ProjectDetailApiTest extends AuthTestSupport {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ProjectRepository projects;
    @Autowired TeamMemberRepository members;
    @Autowired OvertimeService overtime;

    Project project() { return projects.save(Project.builder().name("Ficha " + UUID.randomUUID()).status(ProjectStatus.IN_PROGRESS).build()); }
    TeamMember member() { return members.save(TeamMember.builder().name("Ana").email(UUID.randomUUID()+"@example.test").build()); }

    @Test void detailContainsOnlyProjectDataEvenWhenProjectIsClosed() throws Exception {
        var p=project(); var other=project();
        var registered=member(); var otherMember=member();
        p.setMembers(new HashSet<>(List.of(registered))); p.setStatus(ProjectStatus.CLOSED); projects.save(p);
        other.setMembers(new HashSet<>(List.of(otherMember))); projects.save(other);
        overtime.save(null,new OvertimeRequest(p.getId(),LocalDate.of(2026,11,2),"Ana","Certificación",new BigDecimal("2.25"),"Por confirmar",false));
        overtime.save(null,new OvertimeRequest(other.getId(),LocalDate.of(2026,11,2),"Ana","Otro proyecto",BigDecimal.ONE,"Por confirmar",false));
        mvc.perform(get("/api/projects/"+p.getId()+"/detail").with(owner())).andExpect(status().isOk())
            .andExpect(jsonPath("$.project.status").value("CLOSED"))
            .andExpect(jsonPath("$.project.memberCount").value(1))
            .andExpect(jsonPath("$.tasks").doesNotExist())
            .andExpect(jsonPath("$.members.length()").value(1)).andExpect(jsonPath("$.members[0].id").value(registered.getId()))
            .andExpect(jsonPath("$.overtime.length()").value(1)).andExpect(jsonPath("$.overtime[0].hours").value(2.25));
    }

    @Test void detailRequiresSessionAndRejectsUnknownProject() throws Exception {
        mvc.perform(get("/api/projects/1/detail")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/projects/"+Long.MAX_VALUE+"/detail").with(owner())).andExpect(status().isNotFound());
    }

    @Test void removedModulesAreNoLongerServed() throws Exception {
        for (String path : List.of("/api/tasks","/api/stats","/api/production-incidents"))
            mvc.perform(get(path).with(owner())).andExpect(status().isForbidden());
    }
}
