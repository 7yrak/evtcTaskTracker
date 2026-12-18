package com.tasktracker.service;

import com.tasktracker.model.*;
import com.tasktracker.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:lifecycle;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=", "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect", "spring.jpa.show-sql=false"})
class TeamMemberLifecycleTest extends com.tasktracker.security.AuthTestSupport {
 @Autowired TeamMemberService service;
 @Autowired TeamMemberRepository members;
 @Autowired ProjectRepository projects;
 @Autowired JdbcTemplate db;
 @Autowired DataSource source;

 @BeforeEach void schema(){new ResourceDatabasePopulator(new FileSystemResource("src/main/resources/db/migration/V2__capacidad.sql"),new FileSystemResource("src/main/resources/db/migration/V3__capacidad_personas.sql")).execute(source);}

 private TeamMember person(String name){
  return members.save(TeamMember.builder().name(name).email(name+"@example.test").build());
 }

 @Test void deactivatingEndsFutureAssignmentsAndKeepsHistory(){
  var project=projects.save(Project.builder().name("Bajas").build());
  var leaving=person("sale");
  var today=LocalDate.now(java.time.ZoneId.of("America/Santiago"));
  db.update("INSERT INTO capacity_range(member_id,project_id,starts_on,ends_on,percentage) VALUES(?,?,?,?,50)",leaving.getId(),project.getId(),today.minusDays(10),today.plusDays(10));
  db.update("INSERT INTO capacity_range(member_id,project_id,starts_on,ends_on,percentage) VALUES(?,?,?,?,50)",leaving.getId(),project.getId(),today.plusDays(20),today.plusDays(30));

  var usage=service.usage(leaving.getId());
  assertEquals(2,usage.futureAssignments());
  assertFalse(usage.deletable());
  assertThrows(IllegalArgumentException.class,()->service.delete(leaving.getId()));

  assertFalse(service.deactivate(leaving.getId(),true).active());
  assertEquals(List.of(today.minusDays(1)),db.queryForList("SELECT ends_on FROM capacity_range WHERE member_id=?",LocalDate.class,leaving.getId()));

  assertTrue(service.reactivate(leaving.getId()).active());
 }

 @Test void someoneWithoutHistoryCanBeDeleted(){
  var mistake=person("error");
  assertTrue(service.usage(mistake.getId()).deletable());
  service.delete(mistake.getId());
  assertFalse(members.existsById(mistake.getId()));
 }
}
