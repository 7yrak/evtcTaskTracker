package com.tasktracker.security;

/** Roles de la aplicación. OWNER y ADMIN administran; MEMBER trabaja a diario; VIEWER solo lee. */
public enum UserRole {
    OWNER, ADMIN, MEMBER, VIEWER;

    public boolean canAdminister() {
        return this == OWNER || this == ADMIN;
    }
}
