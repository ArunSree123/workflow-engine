package com.workflow.engine;

import com.workflow.engine.dto.ExecutionDto;
import com.workflow.engine.entity.Execution;
import com.workflow.engine.entity.Rule;
import com.workflow.engine.entity.Step;
import com.workflow.engine.entity.Workflow;
import com.workflow.engine.engine.WorkflowExecutor;
import com.workflow.engine.enums.ExecutionStatus;
import com.workflow.engine.enums.StepType;
import com.workflow.engine.repository.*;
import com.workflow.engine.service.ExecutionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Full end-to-end integration tests that run real executions through the engine
 * against the H2 in-memory database — no mocks.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("End-to-End Workflow Execution Tests")
class WorkflowEngineE2ETest {

    @Autowired WorkflowRepository  workflowRepository;
    @Autowired StepRepository      stepRepository;
    @Autowired RuleRepository      ruleRepository;
    @Autowired ExecutionRepository executionRepository;
    @Autowired ExecutionService    executionService;
    @Autowired WorkflowExecutor    workflowExecutor;

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Workflow buildWorkflow(String name) {
        return workflowRepository.save(Workflow.builder()
                .name(name).version(1).isActive(true).build());
    }

    private Step addStep(Workflow wf, String name, StepType type, int order) {
        return stepRepository.save(Step.builder()
                .workflow(wf).name(name).stepType(type).stepOrder(order).build());
    }

    private void addRule(Step from, String condition, UUID toId, int priority) {
        ruleRepository.save(Rule.builder()
                .step(from).condition(condition).nextStepId(toId).priority(priority).build());
    }

    private Execution trigger(Workflow wf, String data) {
        ExecutionDto.TriggerRequest req = ExecutionDto.TriggerRequest.builder()
                .workflowId(wf.getId()).triggeredBy("e2e-test").data(data).build();
        ExecutionDto.Response resp = executionService.createExecution(req);
        workflowExecutor.execute(resp.getId());
        return executionRepository.findById(resp.getId()).orElseThrow();
    }

    // ── Tests ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Linear 3-step flow: START → TASK → END completes")
    void linearFlow_completes() {
        Workflow wf = buildWorkflow("Linear Flow");

        Step start = addStep(wf, "Start", StepType.START, 1);
        Step task  = addStep(wf, "Do Work", StepType.TASK, 2);
        Step end   = addStep(wf, "End", StepType.END, 3);

        addRule(start, "DEFAULT", task.getId(), 0);
        addRule(task,  "DEFAULT", end.getId(),  0);

        wf.setStartStepId(start.getId());
        workflowRepository.save(wf);

        Execution result = trigger(wf, "{}");

        assertThat(result.getStatus()).isEqualTo(ExecutionStatus.COMPLETED);
        assertThat(result.getEndedAt()).isNotNull();
        assertThat(result.getLogs()).contains("COMPLETED successfully");
    }

    @Test
    @DisplayName("Decision branch: high-value order routes to MANAGER_REVIEW")
    void decisionBranch_highValue_routesToManagerReview() {
        Workflow wf = buildWorkflow("Decision Flow");

        Step start   = addStep(wf, "Start",           StepType.START,    1);
        Step decide  = addStep(wf, "Amount Decision", StepType.DECISION, 2);
        Step manager = addStep(wf, "Manager Review",  StepType.TASK,     3);
        Step auto    = addStep(wf, "Auto Approve",    StepType.TASK,     4);
        Step end     = addStep(wf, "End",             StepType.END,      5);

        addRule(start,   "DEFAULT",              decide.getId(),  0);
        addRule(decide,  "data.amount > 1000",   manager.getId(), 1);
        addRule(decide,  "DEFAULT",              auto.getId(),    99);
        addRule(manager, "DEFAULT",              end.getId(),     0);
        addRule(auto,    "DEFAULT",              end.getId(),     0);

        wf.setStartStepId(start.getId());
        workflowRepository.save(wf);

        Execution result = trigger(wf, "{\"amount\": 2500}");

        assertThat(result.getStatus()).isEqualTo(ExecutionStatus.COMPLETED);
        assertThat(result.getLogs()).contains("Manager Review");
        assertThat(result.getLogs()).doesNotContain("Auto Approve");
    }

    @Test
    @DisplayName("Decision branch: low-value order routes to AUTO_APPROVE")
    void decisionBranch_lowValue_routesToAutoApprove() {
        Workflow wf = buildWorkflow("Decision Flow Low");

        Step start   = addStep(wf, "Start",           StepType.START,    1);
        Step decide  = addStep(wf, "Amount Decision", StepType.DECISION, 2);
        Step manager = addStep(wf, "Manager Review",  StepType.TASK,     3);
        Step auto    = addStep(wf, "Auto Approve",    StepType.TASK,     4);
        Step end     = addStep(wf, "End",             StepType.END,      5);

        addRule(start,   "DEFAULT",             decide.getId(),  0);
        addRule(decide,  "data.amount > 1000",  manager.getId(), 1);
        addRule(decide,  "DEFAULT",             auto.getId(),    99);
        addRule(manager, "DEFAULT",             end.getId(),     0);
        addRule(auto,    "DEFAULT",             end.getId(),     0);

        wf.setStartStepId(start.getId());
        workflowRepository.save(wf);

        Execution result = trigger(wf, "{\"amount\": 50}");

        assertThat(result.getStatus()).isEqualTo(ExecutionStatus.COMPLETED);
        assertThat(result.getLogs()).contains("Auto Approve");
        assertThat(result.getLogs()).doesNotContain("Manager Review");
    }

    @Test
    @DisplayName("Missing startStepId: execution fails gracefully")
    void missingStartStepId_executionFails() {
        Workflow wf = buildWorkflow("No Start Step WF");
        // deliberately no startStepId set

        ExecutionDto.TriggerRequest req = ExecutionDto.TriggerRequest.builder()
                .workflowId(wf.getId()).triggeredBy("e2e-test").build();
        ExecutionDto.Response resp = executionService.createExecution(req);
        workflowExecutor.execute(resp.getId());

        Execution result = executionRepository.findById(resp.getId()).orElseThrow();

        assertThat(result.getStatus()).isEqualTo(ExecutionStatus.FAILED);
        assertThat(result.getLogs()).containsIgnoringCase("startStepId");
    }

    @Test
    @DisplayName("Execution logs accumulate step-by-step entries")
    void executionLogs_accumulateStepEntries() {
        Workflow wf = buildWorkflow("Log Test WF");

        Step start = addStep(wf, "Start",       StepType.START, 1);
        Step task  = addStep(wf, "Process Data", StepType.TASK, 2);
        Step end   = addStep(wf, "End",         StepType.END,   3);

        addRule(start, "DEFAULT", task.getId(), 0);
        addRule(task,  "DEFAULT", end.getId(),  0);

        wf.setStartStepId(start.getId());
        workflowRepository.save(wf);

        Execution result = trigger(wf, "{}");

        assertThat(result.getLogs())
                .contains("Execution STARTED")
                .contains("Start")
                .contains("Process Data")
                .contains("End")
                .contains("COMPLETED successfully");
    }

    @Test
    @DisplayName("Execution with no matching rule terminates as COMPLETED")
    void noMatchingRule_terminatesAsCompleted() {
        Workflow wf = buildWorkflow("No Rule Match WF");

        Step start  = addStep(wf, "Start",    StepType.START, 1);
        Step decide = addStep(wf, "Decision", StepType.DECISION, 2);

        // Only rule that won't match our data
        addRule(start,  "DEFAULT",              decide.getId(), 0);
        addRule(decide, "data.status == 'X'",   UUID.randomUUID(), 0);

        wf.setStartStepId(start.getId());
        workflowRepository.save(wf);

        Execution result = trigger(wf, "{\"status\": \"Y\"}");

        assertThat(result.getStatus()).isEqualTo(ExecutionStatus.COMPLETED);
    }

    @Test
    @DisplayName("String condition equality route works end-to-end")
    void stringCondition_routesCorrectly() {
        Workflow wf = buildWorkflow("String Condition WF");

        Step start    = addStep(wf, "Start",       StepType.START,    1);
        Step approved = addStep(wf, "Approved",    StepType.TASK,     2);
        Step rejected = addStep(wf, "Rejected",    StepType.TASK,     3);
        Step end      = addStep(wf, "End",         StepType.END,      4);

        addRule(start,    "DEFAULT",                    start.getId().equals(start.getId())
                ? approved.getId() : approved.getId(), 99); // placeholder overridden below
        ruleRepository.deleteAll(); // clear placeholder

        addRule(start,    "data.decision == 'APPROVE'", approved.getId(), 1);
        addRule(start,    "DEFAULT",                    rejected.getId(), 99);
        addRule(approved, "DEFAULT",                    end.getId(),      0);
        addRule(rejected, "DEFAULT",                    end.getId(),      0);

        wf.setStartStepId(start.getId());
        workflowRepository.save(wf);

        Execution approvedResult = trigger(wf, "{\"decision\": \"APPROVE\"}");
        assertThat(approvedResult.getStatus()).isEqualTo(ExecutionStatus.COMPLETED);
        assertThat(approvedResult.getLogs()).contains("Approved");
    }
}
