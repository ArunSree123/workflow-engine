package com.workflow.engine.engine;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.workflow.engine.entity.Execution;
import com.workflow.engine.entity.Step;
import com.workflow.engine.entity.Workflow;
import com.workflow.engine.enums.ExecutionStatus;
import com.workflow.engine.enums.StepType;
import com.workflow.engine.repository.ExecutionRepository;
import com.workflow.engine.repository.StepRepository;
import com.workflow.engine.service.ExecutionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Drives step-by-step execution of a workflow instance.
 * Each public method runs in its own transaction to ensure log + status
 * changes are persisted even if a later step fails.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WorkflowExecutor {

    private static final int MAX_ITERATIONS = 100;
    private static final int MAX_RETRIES    = 3;

    private final ExecutionService    executionService;
    private final ExecutionRepository executionRepository;
    private final StepRepository      stepRepository;
    private final RuleEngine          ruleEngine;
    private final ObjectMapper        objectMapper;

    // ── Entry point ──────────────────────────────────────────────────
    public void execute(UUID executionId) {
        Execution execution = executionService.findById(executionId);

        if (execution.getStatus() != ExecutionStatus.PENDING
                && execution.getStatus() != ExecutionStatus.RETRYING) {
            throw new IllegalStateException(
                "Execution " + executionId + " is not in a startable state: " + execution.getStatus());
        }

        markRunning(executionId);

        Workflow workflow = execution.getWorkflow();

        if (workflow.getStartStepId() == null) {
            markFailed(executionId, "Workflow has no startStepId configured");
            return;
        }

        Step currentStep = stepRepository.findById(workflow.getStartStepId()).orElse(null);
        if (currentStep == null) {
            markFailed(executionId, "Start step not found: " + workflow.getStartStepId());
            return;
        }

        Map<String, Object> dataMap = parseData(execution.getData());
        int iterations = 0;

        try {
            while (currentStep != null && iterations++ < MAX_ITERATIONS) {
                addLog(executionId, "Step [" + currentStep.getStepOrder() + "] "
                        + currentStep.getName() + " (" + currentStep.getStepType() + ")");

                setCurrentStep(executionId, currentStep.getId());
                dataMap = processStep(currentStep, dataMap, executionId);

                if (currentStep.getStepType() == StepType.END) {
                    markCompleted(executionId, dataMap);
                    return;
                }

                if (currentStep.getStepType() == StepType.WAIT) {
                    // Paused — will be resumed externally
                    return;
                }

                Optional<Step> next = ruleEngine.evaluateRules(currentStep, dataMap);
                if (next.isEmpty()) {
                    markCompleted(executionId, dataMap);
                    return;
                }
                currentStep = next.get();
            }

            if (iterations >= MAX_ITERATIONS) {
                markFailed(executionId, "Exceeded max step iterations (" + MAX_ITERATIONS + ")");
            }

        } catch (Exception e) {
            log.error("Execution {} failed: {}", executionId, e.getMessage(), e);
            handleFailureWithRetry(executionId, e.getMessage());
        }
    }

    // ── Step processors (each override-friendly) ─────────────────────
    private Map<String, Object> processStep(Step step, Map<String, Object> data, UUID execId) {
        switch (step.getStepType()) {
            case START        -> addLog(execId, "Workflow started");
            case END          -> addLog(execId, "Workflow ending");
            case TASK         -> addLog(execId, "Task executed: " + step.getName());
            case DECISION     -> addLog(execId, "Decision evaluated: " + step.getName());
            case NOTIFICATION -> addLog(execId, "Notification sent: " + step.getName());
            case HTTP_CALL    -> addLog(execId, "HTTP call executed: " + step.getName());
            case SCRIPT       -> addLog(execId, "Script executed: " + step.getName());
            case WAIT         -> addLog(execId, "Execution paused at: " + step.getName());
            case PARALLEL     -> addLog(execId, "Parallel branch: " + step.getName());
            default           -> addLog(execId, "Unknown step type: " + step.getStepType());
        }
        return data;
    }

    // ── Transactional state helpers (each = its own DB commit) ───────

    @Transactional
    public void markRunning(UUID id) {
        Execution e = executionService.findById(id);
        e.setStatus(ExecutionStatus.RUNNING);
        appendLog(e, "Execution STARTED");
        executionRepository.save(e);
        log.info("Execution {} → RUNNING", id);
    }

    @Transactional
    public void markCompleted(UUID id, Map<String, Object> data) {
        Execution e = executionService.findById(id);
        e.setStatus(ExecutionStatus.COMPLETED);
        e.setEndedAt(LocalDateTime.now());
        if (data != null) {
            try { e.setData(objectMapper.writeValueAsString(data)); } catch (Exception ex) { /* ignore */ }
        }
        appendLog(e, "Execution COMPLETED successfully");
        executionRepository.save(e);
        log.info("Execution {} → COMPLETED", id);
    }

    @Transactional
    public void markFailed(UUID id, String reason) {
        Execution e = executionService.findById(id);
        e.setStatus(ExecutionStatus.FAILED);
        e.setEndedAt(LocalDateTime.now());
        appendLog(e, "Execution FAILED: " + reason);
        executionRepository.save(e);
        log.error("Execution {} → FAILED: {}", id, reason);
    }

    @Transactional
    public void setCurrentStep(UUID id, UUID stepId) {
        Execution e = executionService.findById(id);
        e.setCurrentStepId(stepId);
        executionRepository.save(e);
    }

    @Transactional
    public void addLog(UUID id, String message) {
        Execution e = executionService.findById(id);
        appendLog(e, message);
        executionRepository.save(e);
    }

    @Transactional
    public void handleFailureWithRetry(UUID id, String reason) {
        Execution e = executionService.findById(id);
        if (e.getRetries() < MAX_RETRIES) {
            e.setRetries(e.getRetries() + 1);
            e.setStatus(ExecutionStatus.RETRYING);
            appendLog(e, "FAILED (retry #" + e.getRetries() + " of " + MAX_RETRIES + "): " + reason);
            executionRepository.save(e);
            log.warn("Execution {} → RETRYING (attempt {})", id, e.getRetries());
        } else {
            markFailed(id, "Max retries exceeded. Last error: " + reason);
        }
    }

    // ── Log helper ───────────────────────────────────────────────────
    private void appendLog(Execution e, String message) {
        String ts  = LocalDateTime.now().toString().replace("T", " ").substring(0, 23);
        String cur = e.getLogs() != null ? e.getLogs() : "";
        e.setLogs(cur + "[" + ts + "] " + message + "\n");
    }

    // ── Data helpers ──────────────────────────────────────────────────
    @SuppressWarnings("unchecked")
    private Map<String, Object> parseData(String json) {
        if (json == null || json.isBlank()) return new HashMap<>();
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            log.warn("Could not parse execution data: {}", e.getMessage());
            return new HashMap<>();
        }
    }
}
