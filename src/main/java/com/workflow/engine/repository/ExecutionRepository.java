package com.workflow.engine.repository;

import com.workflow.engine.entity.Execution;
import com.workflow.engine.enums.ExecutionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface ExecutionRepository extends JpaRepository<Execution, UUID> {

    List<Execution> findByWorkflowId(UUID workflowId);

    List<Execution> findByStatus(ExecutionStatus status);

    List<Execution> findByWorkflowIdAndStatus(UUID workflowId, ExecutionStatus status);

    List<Execution> findByTriggeredBy(String triggeredBy);

    @Query("SELECT e FROM Execution e WHERE e.workflow.id = :workflowId ORDER BY e.startedAt DESC")
    List<Execution> findRecentByWorkflowId(@Param("workflowId") UUID workflowId);

    @Query("SELECT e FROM Execution e WHERE e.status IN ('PENDING', 'RUNNING', 'RETRYING')")
    List<Execution> findAllActiveExecutions();

    @Query("SELECT e FROM Execution e WHERE e.status = 'FAILED' AND e.retries < :maxRetries")
    List<Execution> findRetryableExecutions(@Param("maxRetries") int maxRetries);

    @Query("SELECT COUNT(e) FROM Execution e WHERE e.workflow.id = :workflowId AND e.status = :status")
    long countByWorkflowIdAndStatus(@Param("workflowId") UUID workflowId, @Param("status") ExecutionStatus status);

    List<Execution> findByStartedAtBetween(LocalDateTime from, LocalDateTime to);
}
