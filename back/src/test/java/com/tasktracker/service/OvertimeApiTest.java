package com.tasktracker.service;

import com.tasktracker.model.*;
import com.tasktracker.repository.*;
import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import java.util.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:hierarchy;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=", "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect", "spring.jpa.show-sql=false", "logging.level.com.tasktracker=INFO"})
@AutoConfigureMockMvc
class OvertimeApiTest extends com.tasktracker.security.AuthTestSupport {
 @Autowired org.springframework.web.context.WebApplicationContext context;
 @org.junit.jupiter.api.BeforeEach void authenticateBusinessApi() {
  mvc=org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(context)
   .apply(org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity())
   .defaultRequest(get("/").with(owner()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
   .build();
 }
 @Autowired MockMvc mvc; @Autowired ObjectMapper json;
 @Autowired ProjectRepository projects;
 Project project(){return projects.save(Project.builder().name("Proyecto " + UUID.randomUUID()).status(ProjectStatus.INITIATED).build());}
 @Test void overtimeCrudPreservesFractionalHoursAndRejectsInvalidEntries()throws Exception {
  Project p=project();String request="{\"projectId\":"+p.getId()+",\"date\":\"2026-10-13\",\"person\":\"Rodrigo\",\"topic\":\"Certificación\",\"hours\":1.5}";
  JsonNode created=json.readTree(mvc.perform(post("/api/overtime").contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
  assertFalse(created.get("sentToManagement").asBoolean());
  assertEquals(1.5,created.get("hours").asDouble());
  assertEquals("Por confirmar",created.get("client").asText());
  Long id=created.get("id").asLong();
  mvc.perform(put("/api/overtime/"+id).contentType(MediaType.APPLICATION_JSON).content(request.replace("1.5","2.25").replace("}",",\"client\":\"Entel\"}"))).andExpect(status().isOk()).andExpect(jsonPath("$.hours").value(2.25)).andExpect(jsonPath("$.client").value("Entel"));
  mvc.perform(put("/api/overtime/"+id).contentType(MediaType.APPLICATION_JSON).content(request.replace("}",",\"sentToManagement\":true}")))
   .andExpect(status().isOk()).andExpect(jsonPath("$.sentToManagement").value(true));
  mvc.perform(put("/api/overtime/"+id).contentType(MediaType.APPLICATION_JSON).content(request))
   .andExpect(status().isOk()).andExpect(jsonPath("$.sentToManagement").value(true));
  byte[] excel=mvc.perform(post("/api/overtime/export/excel").contentType(MediaType.APPLICATION_JSON).content("["+id+"]"))
   .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
  try(var book=new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(excel))) {
   var sheet=book.getSheetAt(0);
   assertEquals(6,sheet.getRow(0).getLastCellNum());
   assertEquals("Proyecto",sheet.getRow(0).getCell(4).getStringCellValue());
   assertEquals("Rodrigo",sheet.getRow(1).getCell(1).getStringCellValue());
   assertEquals(1.5,sheet.getRow(1).getCell(2).getNumericCellValue());
   assertEquals(2,sheet.getLastRowNum());
  }
  mvc.perform(put("/api/overtime/"+id).contentType(MediaType.APPLICATION_JSON).content(request.replace("}",",\"sentToManagement\":false}")))
   .andExpect(status().isOk()).andExpect(jsonPath("$.sentToManagement").value(false));
  for(String bad:List.of(request.replace("1.5","0"),request.replace("1.5","25"),request.replace("Certificación"," "),request.replace("Rodrigo"," ")))
   mvc.perform(post("/api/overtime").contentType(MediaType.APPLICATION_JSON).content(bad)).andExpect(status().isBadRequest());
  String bulk="{\"ids\":["+id+"],\"sentToManagement\":true}";
  mvc.perform(put("/api/overtime/status").contentType(MediaType.APPLICATION_JSON).content(bulk))
   .andExpect(status().isOk()).andExpect(jsonPath("$[0].sentToManagement").value(true));
  mvc.perform(put("/api/overtime/status").contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[],\"sentToManagement\":true}")).andExpect(status().isBadRequest());
  mvc.perform(put("/api/overtime/status").contentType(MediaType.APPLICATION_JSON).content(bulk.replace("["+id+"]","["+id+",999999]").replace("true","false"))).andExpect(status().isNotFound());
  mvc.perform(delete("/api/overtime/"+id)).andExpect(status().isNoContent());
 }
}
