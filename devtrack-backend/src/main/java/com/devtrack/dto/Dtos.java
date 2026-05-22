package com.devtrack.dto;

import com.devtrack.model.Role;
import com.devtrack.model.Task;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

// ─────────────────────────────────────────────────────────────────────────────
// Auth DTOs
// ─────────────────────────────────────────────────────────────────────────────

@Data
class RegisterRequest {
    @NotBlank String name;
    @Email @NotBlank String email;
    @NotBlank @Size(min = 8, message = "Password must be at least 8 characters") String password;
}

@Data
class LoginRequest {
    @Email @NotBlank String email;
    @NotBlank String password;
}

@Data @Builder @AllArgsConstructor @NoArgsConstructor
class AuthResponse {
    private String accessToken;
    private String refreshToken;
    private String tokenType = "Bearer";
    private UserResponse user;
}

@Data @Builder @AllArgsConstructor @NoArgsConstructor
class RefreshTokenRequest {
    @NotBlank String refreshToken;
}

// ─────────────────────────────────────────────────────────────────────────────
// User DTOs
// ─────────────────────────────────────────────────────────────────────────────

@Data @Builder @AllArgsConstructor @NoArgsConstructor
class UserResponse {
    private Long id;
    private String name;
    private String email;
    private Role role;
    private String avatarUrl;
    private String provider;
    private LocalDateTime lastLogin;
}

@Data
class UpdateRoleRequest {
    private Role role;
}

// ─────────────────────────────────────────────────────────────────────────────
// Task DTOs
// ─────────────────────────────────────────────────────────────────────────────

@Data
class TaskRequest {
    @NotBlank String title;
    String description;
    Task.Priority priority = Task.Priority.MEDIUM;
    String tag;
    LocalDate dueDate;
    Long assigneeId;
    @NotBlank Long projectId;
}

@Data
class MoveTaskRequest {
    Task.TaskStatus newStatus;
}

@Data @Builder @AllArgsConstructor @NoArgsConstructor
class TaskResponse {
    private Long id;
    private String title;
    private String description;
    private Task.TaskStatus status;
    private Task.Priority priority;
    private String tag;
    private LocalDate dueDate;
    private Long projectId;
    private UserResponse createdBy;
    private UserResponse assignee;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

// ─────────────────────────────────────────────────────────────────────────────
// Project DTOs
// ─────────────────────────────────────────────────────────────────────────────

@Data
class ProjectRequest {
    @NotBlank String name;
    String description;
}

@Data @Builder @AllArgsConstructor @NoArgsConstructor
class ProjectResponse {
    private Long id;
    private String name;
    private String description;
    private String status;
    private UserResponse owner;
    private long todoCount;
    private long inProgressCount;
    private long reviewCount;
    private long doneCount;
    private LocalDateTime createdAt;
}

// ─────────────────────────────────────────────────────────────────────────────
// WebSocket event DTOs
// ─────────────────────────────────────────────────────────────────────────────

@Data @Builder @AllArgsConstructor @NoArgsConstructor
class TaskEvent {
    public enum EventType { CREATED, UPDATED, MOVED, DELETED }
    private EventType type;
    private TaskResponse task;
    private String performedBy;
    private LocalDateTime timestamp;
}
