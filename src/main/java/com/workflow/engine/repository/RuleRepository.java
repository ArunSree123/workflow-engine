package com.workflow.engine.repository;

import com.workflow.engine.entity.Rule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface RuleRepository extends JpaRepository<Rule, UUID> {

    List<Rule> findByStepIdOrderByPriorityAsc(UUID stepId);

    List<Rule> findByNextStepId(UUID nextStepId);

    @Query("SELECT r FROM Rule r WHERE r.step.id = :stepId ORDER BY r.priority ASC")
    List<Rule> findRulesByStepIdPrioritized(@Param("stepId") UUID stepId);

    void deleteAllByStepId(UUID stepId);

    long countByStepId(UUID stepId);
}
