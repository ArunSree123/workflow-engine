package com.workflow.engine.repository;

import com.workflow.engine.entity.Step;
import com.workflow.engine.enums.StepType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface StepRepository extends JpaRepository<Step, UUID> {

    List<Step> findByWorkflowIdOrderByStepOrderAsc(UUID workflowId);

    List<Step> findByWorkflowIdAndStepType(UUID workflowId, StepType stepType);

    Optional<Step> findByWorkflowIdAndStepOrder(UUID workflowId, Integer stepOrder);

    @Query("SELECT s FROM Step s WHERE s.workflow.id = :workflowId ORDER BY s.stepOrder ASC")
    List<Step> findOrderedStepsByWorkflowId(@Param("workflowId") UUID workflowId);

    void deleteAllByWorkflowId(UUID workflowId);

    long countByWorkflowId(UUID workflowId);
}
