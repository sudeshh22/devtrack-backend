package com.devtrack.service;

import com.devtrack.dto.*;
import com.devtrack.model.Project;
import com.devtrack.model.Task;
import com.devtrack.model.User;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.TaskRepository;
import com.devtrack.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * TaskService — core business logic for the Kanban board.
 *
 * Caching strategy:
 *  - GET tasks for a project → cached in Redis (key: projectId)
 *  - Any mutation (create/update/move/delete) → evicts the cache
 *
 * Real-time strategy:
 *  - After every mutation, broadcast a TaskEvent to /topic/project/{id}/tasks
 *  - All connected React clients update their board without refreshing
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TaskService {

    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;  // WebSocket

    // ── Read (cached) ─────────────────────────────────────────────────────────

    @Cacheable(value = "tasks", key = "#projectId")
    public List<TaskResponse> getTasksByProject(Long projectId) {
        log.debug("[Cache MISS] Loading tasks from DB for project {}", projectId);
        return taskRepository.findByProjectIdOrderByCreatedAtDesc(projectId)
            .stream().map(this::toResponse).collect(Collectors.toList());
    }

    public TaskResponse getTaskById(Long taskId) {
        Task task = findTask(taskId);
        return toResponse(task);
    }

    // ── Create ────────────────────────────────────────────────────────────────

    @Transactional
    @CacheEvict(value = "tasks", key = "#request.projectId")
    public TaskResponse createTask(TaskRequest request, User creator) {
        Project project = projectRepository.findById(request.getProjectId())
            .orElseThrow(() -> new IllegalArgumentException("Project not found: " + request.getProjectId()));

        User assignee = request.getAssigneeId() != null
            ? userRepository.findById(request.getAssigneeId())
                .orElseThrow(() -> new IllegalArgumentException("Assignee not found"))
            : creator;

        Task task = Task.builder()
            .title(request.getTitle())
            .description(request.getDescription())
            .priority(request.getPriority())
            .tag(request.getTag())
            .dueDate(request.getDueDate())
            .project(project)
            .createdBy(creator)
            .assignee(assignee)
            .status(Task.TaskStatus.TODO)
            .build();

        taskRepository.save(task);
        log.info("Task created: '{}' in project {} by {}", task.getTitle(), project.getId(), creator.getEmail());

        TaskResponse response = toResponse(task);
        broadcastTaskEvent(project.getId(), TaskEvent.EventType.CREATED, response, creator.getEmail());
        return response;
    }

    // ── Update ────────────────────────────────────────────────────────────────

    @Transactional
    @CacheEvict(value = "tasks", key = "#result.projectId")
    public TaskResponse updateTask(Long taskId, TaskRequest request, User editor) {
        Task task = findTask(taskId);

        task.setTitle(request.getTitle());
        task.setDescription(request.getDescription());
        task.setPriority(request.getPriority());
        task.setTag(request.getTag());
        task.setDueDate(request.getDueDate());

        if (request.getAssigneeId() != null) {
            User assignee = userRepository.findById(request.getAssigneeId())
                .orElseThrow(() -> new IllegalArgumentException("Assignee not found"));
            task.setAssignee(assignee);
        }

        taskRepository.save(task);

        TaskResponse response = toResponse(task);
        broadcastTaskEvent(task.getProject().getId(), TaskEvent.EventType.UPDATED, response, editor.getEmail());
        return response;
    }

    // ── Move (Kanban drag-and-drop) ───────────────────────────────────────────

    @Transactional
    @CacheEvict(value = "tasks", key = "#result.projectId")
    public TaskResponse moveTask(Long taskId, MoveTaskRequest request, User mover) {
        Task task = findTask(taskId);
        Task.TaskStatus oldStatus = task.getStatus();

        task.setStatus(request.getNewStatus());
        taskRepository.save(task);

        log.info("Task '{}' moved: {} → {} by {}", task.getTitle(), oldStatus, request.getNewStatus(), mover.getEmail());

        TaskResponse response = toResponse(task);
        broadcastTaskEvent(task.getProject().getId(), TaskEvent.EventType.MOVED, response, mover.getEmail());
        return response;
    }

    // ── Delete ────────────────────────────────────────────────────────────────

    @Transactional
    public void deleteTask(Long taskId, User deleter) {
        Task task = findTask(taskId);
        Long projectId = task.getProject().getId();

        taskRepository.delete(task);
        log.info("Task {} deleted by {}", taskId, deleter.getEmail());

        // Evict cache and broadcast deletion
        evictTasksCache(projectId);
        TaskResponse response = TaskResponse.builder().id(taskId).projectId(projectId).build();
        broadcastTaskEvent(projectId, TaskEvent.EventType.DELETED, response, deleter.getEmail());
    }

    @CacheEvict(value = "tasks", key = "#projectId")
    public void evictTasksCache(Long projectId) {
        log.debug("[Cache EVICT] tasks for project {}", projectId);
    }

    // ── WebSocket broadcast ───────────────────────────────────────────────────

    /**
     * Async broadcast to all clients subscribed to /topic/project/{id}/tasks.
     * React boards update in real time without polling.
     */
    @Async
    protected void broadcastTaskEvent(Long projectId, TaskEvent.EventType type, TaskResponse task, String by) {
        TaskEvent event = TaskEvent.builder()
            .type(type)
            .task(task)
            .performedBy(by)
            .timestamp(LocalDateTime.now())
            .build();

        messagingTemplate.convertAndSend("/topic/project/" + projectId + "/tasks", event);
        log.debug("[WS] Broadcast {} event for project {} by {}", type, projectId, by);
    }

    // ── Mapper ────────────────────────────────────────────────────────────────

    private TaskResponse toResponse(Task task) {
        return TaskResponse.builder()
            .id(task.getId())
            .title(task.getTitle())
            .description(task.getDescription())
            .status(task.getStatus())
            .priority(task.getPriority())
            .tag(task.getTag())
            .dueDate(task.getDueDate())
            .projectId(task.getProject().getId())
            .createdBy(AuthService.toUserResponse(task.getCreatedBy()))
            .assignee(task.getAssignee() != null ? AuthService.toUserResponse(task.getAssignee()) : null)
            .createdAt(task.getCreatedAt())
            .updatedAt(task.getUpdatedAt())
            .build();
    }

    private Task findTask(Long taskId) {
        return taskRepository.findById(taskId)
            .orElseThrow(() -> new IllegalArgumentException("Task not found: " + taskId));
    }
}
