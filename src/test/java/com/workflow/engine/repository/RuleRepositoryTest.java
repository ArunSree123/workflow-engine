package com.workflow.engine.repository;

import com.workflow.engine.entity.Rule;
import com.workflow.engine.entity.Step;
import com.workflow.engine.entity.Workflow;
import com.workflow.engine.enums.StepType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@DisplayName("RuleRepository JPA Tests")
class RuleRepositoryTest {

    @Autowired RuleRepository     ruleRepository;
    @Autowired StepRepository     stepRepository;
    @Autowired WorkflowRepository workflowRepository;

    private Step step;

    @BeforeEach
    void setUp() {
        Workflow workflow = workflowRepository.save(Workflow.builder()
                .name("Rule Test Workflow").version(1).isActive(true).build());
        step = stepRepository.save(Step.builder()
                .workflow(workflow).name("Decision").stepType(StepType.DECISION).stepOrder(1).build());
    }

    private Rule saveRule(String condition, UUID nextStepId, int priority) {
        return ruleRepository.save(Rule.builder()
                .step(step).condition(condition).nextStepId(nextStepId).priority(priority).build());
    }

    @Test
    @DisplayName("findByStepIdOrderByPriorityAsc: returns rules sorted by priority")
    void findByStepIdOrderByPriorityAsc_sortedCorrectly() {
        UUID next1 = UUID.randomUUID();
        UUID next2 = UUID.randomUUID();

        saveRule("data.amount > 100", next1, 5);
        saveRule("DEFAULT",           next2, 1);

        List<Rule> rules = ruleRepository.findByStepIdOrderByPriorityAsc(step.getId());

        assertThat(rules).hasSize(2);
        assertThat(rules.get(0).getPriority()).isLessThanOrEqualTo(rules.get(1).getPriority());
    }

    @Test
    @DisplayName("findRulesByStepIdPrioritized: uses @Query, same ordering guarantee")
    void findRulesByStepIdPrioritized_returnsSortedByPriority() {
        saveRule("data.x == 'A'", UUID.randomUUID(), 10);
        saveRule("DEFAULT",       UUID.randomUUID(), 0);

        List<Rule> rules = ruleRepository.findRulesByStepIdPrioritized(step.getId());

        assertThat(rules.get(0).getPriority()).isEqualTo(0);
        assertThat(rules.get(1).getPriority()).isEqualTo(10);
    }

    @Test
    @DisplayName("deleteAllByStepId: removes all rules for step")
    void deleteAllByStepId_removesCorrectly() {
        saveRule("DEFAULT", UUID.randomUUID(), 0);
        saveRule("data.x > 1", UUID.randomUUID(), 1);

        ruleRepository.deleteAllByStepId(step.getId());

        assertThat(ruleRepository.findByStepIdOrderByPriorityAsc(step.getId())).isEmpty();
    }

    @Test
    @DisplayName("countByStepId: returns correct rule count")
    void countByStepId_correctCount() {
        saveRule("DEFAULT",      UUID.randomUUID(), 0);
        saveRule("data.a == 1",  UUID.randomUUID(), 1);
        saveRule("data.b == 2",  UUID.randomUUID(), 2);

        assertThat(ruleRepository.countByStepId(step.getId())).isEqualTo(3);
    }
}
