package com.devtrack.repository;

import com.devtrack.model.Task;
import com.devtrack.model.Task.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

@Repository
public interface TaskRepository extends JpaRepository<Task, Long> {

    List<Task> findByProjectIdOrderByCreatedAtDesc(Long projectId);

    List<Task> findByProjectIdAndStatus(Long projectId, TaskStatus status);

    List<Task> findByAssigneeId(Long assigneeId);

    long countByProjectIdAndStatus(Long projectId, TaskStatus status);

    /** Summary: count per status for a given project */
    @Query("SELECT t.status as status, COUNT(t) as count FROM Task t WHERE t.project.id = :projectId GROUP BY t.status")
    List<Map<String, Object>> countByStatusForProject(Long projectId);
}
