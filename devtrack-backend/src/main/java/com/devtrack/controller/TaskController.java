package com.devtrack.controller;

import com.devtrack.dto.*;
import com.devtrack.model.User;
import com.devtrack.service.TaskService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Task REST API + WebSocket handler.
 *
 * REST endpoints (JWT-protected):
 *  GET    /api/tasks/project/{projectId}  → list all tasks for a project (cached)
 *  GET    /api/tasks/{id}                 → get one task
 *  POST   /api/tasks                      → create task (rate-limited to 20/hr)
 *  PUT    /api/tasks/{id}                 → update task
 *  PATCH  /api/tasks/{id}/move            → move to new Kanban column
 *  DELETE /api/tasks/{id}                 → delete task (ADMIN only)
 *
 * WebSocket (STOMP):
 *  /app/task/move  → handle drag-and-drop move, broadcast to /topic/project/{id}/tasks
 */
@RestController
@RequestMapping("/api/tasks")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;

    // ── REST ─────────────────────────────────────────────────────────────────

    @GetMapping("/project/{projectId}")
    public ResponseEntity<List<TaskResponse>> getTasksByProject(@PathVariable Long projectId) {
        return ResponseEntity.ok(taskService.getTasksByProject(projectId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<TaskResponse> getTask(@PathVariable Long id) {
        return ResponseEntity.ok(taskService.getTaskById(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DEVELOPER')")
    public ResponseEntity<TaskResponse> createTask(
            @Valid @RequestBody TaskRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(taskService.createTask(request, currentUser));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DEVELOPER')")
    public ResponseEntity<TaskResponse> updateTask(
            @PathVariable Long id,
            @Valid @RequestBody TaskRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(taskService.updateTask(id, request, currentUser));
    }

    /** Drag-and-drop endpoint — moves card to a different column */
    @PatchMapping("/{id}/move")
    @PreAuthorize("hasAnyRole('ADMIN', 'DEVELOPER')")
    public ResponseEntity<TaskResponse> moveTask(
            @PathVariable Long id,
            @RequestBody MoveTaskRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(taskService.moveTask(id, request, currentUser));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteTask(
            @PathVariable Long id,
            @AuthenticationPrincipal User currentUser) {
        taskService.deleteTask(id, currentUser);
        return ResponseEntity.noContent().build();
    }

    // ── WebSocket (STOMP) ─────────────────────────────────────────────────────

    /**
     * Client sends: client.publish({ destination: '/app/task/move', body: JSON })
     * Server processes move and broadcasts to /topic/project/{id}/tasks
     */
    @MessageMapping("/task/move")
    public void handleWebSocketMove(
            @Payload MoveTaskRequest request,
            org.springframework.security.core.Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        // Extract taskId from payload (extend MoveTaskRequest to include it)
        // taskService.moveTask(request.getTaskId(), request, user);
        // ↑ Uncomment and add taskId field to MoveTaskRequest for full WS flow
    }
}
