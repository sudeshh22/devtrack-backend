package com.devtrack.controller;

import com.devtrack.dto.*;
import com.devtrack.model.*;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.TaskRepository;
import com.devtrack.repository.UserRepository;
import com.devtrack.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

// ─────────────────────────────────────────────────────────────────────────────
// Project Controller
// ─────────────────────────────────────────────────────────────────────────────

@RestController
@RequestMapping("/api/projects")
@RequiredArgsConstructor
class ProjectController {

    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;

    @GetMapping
    public ResponseEntity<List<ProjectResponse>> getMyProjects(@AuthenticationPrincipal User user) {
        List<Project> projects = projectRepository.findAllByMemberId(user.getId());
        return ResponseEntity.ok(projects.stream().map(p -> toResponse(p)).collect(Collectors.toList()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProjectResponse> getProject(@PathVariable Long id) {
        Project project = projectRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Project not found: " + id));
        return ResponseEntity.ok(toResponse(project));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DEVELOPER')")
    public ResponseEntity<ProjectResponse> createProject(
            @Valid @RequestBody ProjectRequest request,
            @AuthenticationPrincipal User owner) {

        Project project = Project.builder()
            .name(request.getName())
            .description(request.getDescription())
            .owner(owner)
            .build();
        project.getMembers().add(owner);  // owner is also a member
        projectRepository.save(project);

        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(project));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteProject(@PathVariable Long id) {
        projectRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    private ProjectResponse toResponse(Project p) {
        return ProjectResponse.builder()
            .id(p.getId())
            .name(p.getName())
            .description(p.getDescription())
            .status(p.getStatus().name())
            .owner(AuthService.toUserResponse(p.getOwner()))
            .todoCount(taskRepository.countByProjectIdAndStatus(p.getId(), Task.TaskStatus.TODO))
            .inProgressCount(taskRepository.countByProjectIdAndStatus(p.getId(), Task.TaskStatus.IN_PROGRESS))
            .reviewCount(taskRepository.countByProjectIdAndStatus(p.getId(), Task.TaskStatus.REVIEW))
            .doneCount(taskRepository.countByProjectIdAndStatus(p.getId(), Task.TaskStatus.DONE))
            .createdAt(p.getCreatedAt())
            .build();
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// User / Team Controller
// ─────────────────────────────────────────────────────────────────────────────

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
class UserController {

    private final UserRepository userRepository;

    /** Current logged-in user profile */
    @GetMapping("/me")
    public ResponseEntity<UserResponse> getMe(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(AuthService.toUserResponse(user));
    }

    /** All users — for team management (ADMIN/DEVELOPER) */
    @GetMapping
    @Cacheable(value = "users", key = "'all'")
    public ResponseEntity<List<UserResponse>> getAllUsers() {
        List<UserResponse> users = userRepository.findAll()
            .stream().map(AuthService::toUserResponse).collect(Collectors.toList());
        return ResponseEntity.ok(users);
    }

    /** Update a user's role — ADMIN only (RBAC enforcement) */
    @PutMapping("/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> updateRole(
            @PathVariable Long id,
            @RequestBody UpdateRoleRequest request) {

        User user = userRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("User not found: " + id));
        user.setRole(request.getRole());
        userRepository.save(user);
        return ResponseEntity.ok(AuthService.toUserResponse(user));
    }
}
