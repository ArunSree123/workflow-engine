package com.workflow.engine.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.workflow.engine.entity.Execution;
import com.workflow.engine.entity.Step;
import com.workflow.engine.entity.Workflow;
import com.workflow.engine.enums.ExecutionStatus;
import com.workflow.engine.enums.StepType;
import com.workflow.engine.repository.StepRepository;
import com.workflow.engine.service.ExecutionService;
import com.workflow.engine.service.WorkflowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("WorkflowExecutor Unit Tests")
class WorkflowExecutorTest {

    @Mock private WorkflowService workflowService;
    @Mock private ExecutionService executionService;
    @Mock private StepRepository stepRepository;
    @Mock private RuleEngine ruleEngine;

    @InjectMocks
    private WorkflowExecutor workflowExecutor;

    // ObjectMapper needs a real instance (no external deps)
    private final ObjectMapper objectMapper = new ObjectMapper();

    private Workflow workflow;
    private Step startStep;
    private Step endStep;
    private Execution execution;

    @BeforeEach
    void setUp() throws Exception {
        // Inject real ObjectMapper via reflection since @InjectMocks won't pick it up
        var field = WorkflowExecutor.class.getDeclaredField("objectMapper");
        field.setAccessible(true);
        field.set(workflowExecutor, objectMapper);

        UUID startStepId = UUID.randomUUID();
        UUID endStepId   = UUID.randomUUID();

        workflow = Workflow.builder()
                .id(UUID.randomUUID())
                .name("Test Workflow")
                .version(1)
                .isActive(true)
                .startStepId(startStepId)
                .build();

        startStep = Step.builder()
                .id(startStepId)
                .workflow(workflow)
                .name("Start")
                .stepType(StepType.START)
                .stepOrder(1)
                .build();

        endStep = Step.builder()
                .id(endStepId)
                .workflow(workflow)
                .name("End")
                .stepType(StepType.END)
                .stepOrder(2)
                .build();

        execution = Execution.builder()
                .id(UUID.randomUUID())
                .workflow(workflow)
                .workflowVersion(1)
                .status(ExecutionStatus.PENDING)
                .data("{}")
                .logs("")
                .retries(0)
                .build();
    }

    // ── Happy path ────────────────────────────────────────────────────────────

    @Test
    @DisplayName("execute: START → END completes successfully")
    void execute_startToEnd_completes() {
        when(executionService.findById(execution.getId())).thenReturn(execution);
        when(stepRepository.findById(workflow.getStartStepId())).thenReturn(Optional.of(startStep));
        // START step → rule engine returns END step
        when(ruleEngine.evaluateRules(eq(startStep), any())).thenReturn(Optional.of(endStep));
        // END step terminates immediately (no rule eval needed)

        workflowExecutor.execute(execution.getId());

        // Execution should be COMPLETED
        verify(executionService, atLeastOnce()).save(argThat(e ->
                e.getStatus() == ExecutionStatus.COMPLETED));
    }

    @Test
    @DisplayName("execute: no matching rule after START terminates gracefully")
    void execute_noRuleMatch_completesGracefully() {
        when(executionService.findById(execution.getId())).thenReturn(execution);
        when(stepRepository.findById(workflow.getStartStepId())).thenReturn(Optional.of(startStep));
        when(ruleEngine.evaluateRules(eq(startStep), any())).thenReturn(Optional.empty());

        workflowExecutor.execute(execution.getId());

        verify(executionService, atLeastOnce()).save(argThat(e ->
                e.getStatus() == ExecutionStatus.COMPLETED));
    }

    // ── Error paths ───────────────────────────────────────────────────────────

    @Test
    @DisplayName("execute: no startStepId on workflow fails execution")
    void execute_noStartStep_fails() {
        workflow.setStartStepId(null);
        when(executionService.findById(execution.getId())).thenReturn(execution);

        workflowExecutor.execute(execution.getId());

        verify(executionService, atLeastOnce()).save(argThat(e ->
                e.getStatus() == ExecutionStatus.FAILED));
    }

    @Test
    @DisplayName("execute: missing start step record fails execution")
    void execute_startStepNotFound_fails() {
        when(executionService.findById(execution.getId())).thenReturn(execution);
        when(stepRepository.findById(workflow.getStartStepId())).thenReturn(Optional.empty());

        workflowExecutor.execute(execution.getId());

        verify(executionService, atLeastOnce()).save(argThat(e ->
                e.getStatus() == ExecutionStatus.FAILED));
    }

    @Test
    @DisplayName("execute: non-startable status throws IllegalStateException")
    void execute_nonStartableStatus_throws() {
        execution.setStatus(ExecutionStatus.COMPLETED);
        when(executionService.findById(execution.getId())).thenReturn(execution);

        assertThatThrownBy(() -> workflowExecutor.execute(execution.getId()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not in a startable state");
    }

    // ── Multi-step ────────────────────────────────────────────────────────────

    @Test
    @DisplayName("execute: three-step chain START → TASK → END completes")
    void execute_threeStepChain_completes() {
        Step taskStep = Step.builder()
                .id(UUID.randomUUID())
                .workflow(workflow)
                .name("Do Work")
                .stepType(StepType.TASK)
                .stepOrder(2)
                .build();

        when(executionService.findById(execution.getId())).thenReturn(execution);
        when(stepRepository.findById(workflow.getStartStepId())).thenReturn(Optional.of(startStep));
        when(ruleEngine.evaluateRules(eq(startStep), any())).thenReturn(Optional.of(taskStep));
        when(ruleEngine.evaluateRules(eq(taskStep),  any())).thenReturn(Optional.of(endStep));

        workflowExecutor.execute(execution.getId());

        verify(executionService, atLeastOnce()).save(argThat(e ->
                e.getStatus() == ExecutionStatus.COMPLETED));
    }

    @Test
    @DisplayName("execute: RETRYING status is a valid start state")
    void execute_retryingStatus_startsSuccessfully() {
        execution.setStatus(ExecutionStatus.RETRYING);
        when(executionService.findById(execution.getId())).thenReturn(execution);
        when(stepRepository.findById(workflow.getStartStepId())).thenReturn(Optional.of(startStep));
        when(ruleEngine.evaluateRules(eq(startStep), any())).thenReturn(Optional.of(endStep));

        workflowExecutor.execute(execution.getId());

        verify(executionService, atLeastOnce()).save(argThat(e ->
                e.getStatus() == ExecutionStatus.COMPLETED));
    }
}
