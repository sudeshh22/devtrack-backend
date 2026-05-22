package com.devtrack.model;

/**
 * Role-Based Access Control (RBAC) roles.
 *
 * ADMIN     → full access: manage team, delete projects, all endpoints
 * DEVELOPER → create/edit tasks, comment, view analytics
 * VIEWER    → read-only access
 */
public enum Role {
    ADMIN,
    DEVELOPER,
    VIEWER
}
