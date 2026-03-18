package com.workflow.engine.repository;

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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@DisplayName("StepRepository JPA Tests")
class StepRepositoryTest {

    @Autowired StepRepository     stepRepository;
    @Autowired WorkflowRepository workflowRepository;

    private Workflow workflow;

    @BeforeEach
    void setUp() {
        workflow = workflowRepository.save(Workflow.builder()
                .name("Step Repo Test WF").version(1).isActive(true).build());
    }

    private Step saveStep(String name, StepType type, int order) {
        return stepRepository.save(Step.builder()
                .workflow(workflow).name(name).stepType(type).stepOrder(order).build());
    }

    @Test
    @DisplayName("findByWorkflowIdOrderByStepOrderAsc: returns steps sorted by order")
    void findByWorkflowIdOrderByStepOrderAsc_sorted() {
        saveStep("Step C", StepType.TASK, 3);
        saveStep("Step A", StepType.START, 1);
        saveStep("Step B", StepType.TASK, 2);

        List<Step> steps = stepRepository.findByWorkflowIdOrderByStepOrderAsc(workflow.getId());

        assertThat(steps).hasSize(3);
        assertThat(steps.get(0).getStepOrder()).isEqualTo(1);
        assertThat(steps.get(1).getStepOrder()).isEqualTo(2);
        assertThat(steps.get(2).getStepOrder()).isEqualTo(3);
    }

    @Test
    @DisplayName("findByWorkflowIdAndStepType: filters by type")
    void findByWorkflowIdAndStepType_filtered() {
        saveStep("Start",    StepType.START,    1);
        saveStep("Task One", StepType.TASK,     2);
        saveStep("Task Two", StepType.TASK,     3);
        saveStep("End",      StepType.END,      4);

        List<Step> tasks = stepRepository.findByWorkflowIdAndStepType(workflow.getId(), StepType.TASK);

        assertThat(tasks).hasSize(2)
                .allMatch(s -> s.getStepType() == StepType.TASK);
    }

    @Test
    @DisplayName("findByWorkflowIdAndStepOrder: returns correct step")
    void findByWorkflowIdAndStepOrder_found() {
        saveStep("Target Step", StepType.TASK, 5);

        Optional<Step> result = stepRepository.findByWorkflowIdAndStepOrder(workflow.getId(), 5);

        assertThat(result).isPresent();
        assertThat(result.get().getName()).isEqualTo("Target Step");
    }

    @Test
    @DisplayName("findOrderedStepsByWorkflowId: @Query returns same ordered list")
    void findOrderedStepsByWorkflowId_queryWorks() {
        saveStep("Z Step", StepType.TASK, 2);
        saveStep("A Step", StepType.START, 1);

        List<Step> steps = stepRepository.findOrderedStepsByWorkflowId(workflow.getId());

        assertThat(steps.get(0).getName()).isEqualTo("A Step");
        assertThat(steps.get(1).getName()).isEqualTo("Z Step");
    }

    @Test
    @DisplayName("deleteAllByWorkflowId: removes all steps for workflow")
    void deleteAllByWorkflowId_deletesAll() {
        saveStep("Step 1", StepType.START, 1);
        saveStep("Step 2", StepType.END,   2);

        stepRepository.deleteAllByWorkflowId(workflow.getId());

        assertThat(stepRepository.findByWorkflowIdOrderByStepOrderAsc(workflow.getId())).isEmpty();
    }

    @Test
    @DisplayName("countByWorkflowId: returns accurate count")
    void countByWorkflowId_correct() {
        saveStep("S1", StepType.START, 1);
        saveStep("S2", StepType.TASK,  2);
        saveStep("S3", StepType.END,   3);

        assertThat(stepRepository.countByWorkflowId(workflow.getId())).isEqualTo(3);
    }
}
