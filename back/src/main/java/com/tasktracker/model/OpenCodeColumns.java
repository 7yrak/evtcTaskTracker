package com.tasktracker.model;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Cada valor se guarda como su código de texto. */
public final class OpenCodeColumns {
    private OpenCodeColumns(){}
    @Converter(autoApply=true) public static class ProjectStatusColumn implements AttributeConverter<ProjectStatus,String> {
        public String convertToDatabaseColumn(ProjectStatus value){return value==null?null:value.name();}
        public ProjectStatus convertToEntityAttribute(String code){return ProjectStatus.stored(code);}
    }
    @Converter(autoApply=true) public static class ReminderStatusColumn implements AttributeConverter<ReminderStatus,String> {
        public String convertToDatabaseColumn(ReminderStatus value){return value==null?null:value.name();}
        public ReminderStatus convertToEntityAttribute(String code){return ReminderStatus.stored(code);}
    }
}
