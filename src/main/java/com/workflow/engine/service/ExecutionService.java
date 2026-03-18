package com.workflow.engine.service;

import com.workflow.engine.dto.ExecutionDto;
import com.workflow.engine.entity.Execution;
import com.workflow.engine.entity.Workflow;
import com.workflow.engine.enums.ExecutionStatus;
import com.workflow.engine.repository.ExecutionRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ExecutionService {

    private final ExecutionRepository executionRepository;
    private final WorkflowService     workflowService;

    @Transactional
    public ExecutionDto.Response createExecution(ExecutionDto.TriggerRequest request) {
        Workflow workflow = workflowService.findById(request.getWorkflowId());
        if (!workflow.getIsActive()) {
            throw new IllegalStateException("Workflow is not active: " + request.getWorkflowId());
        }
        String ts = LocalDateTime.now().toString().replace("T"," ").substring(0, 23);
        Execution execution = Execution.builder()
                .workflow(workflow)
                .workflowVersion(workflow.getVersion())
                .status(ExecutionStatus.PENDING)
                .data(request.getData())
                .triggeredBy(request.getTriggeredBy())
                .currentStepId(workflow.getStartStepId())
                .logs("[" + ts + "] Execution created\n")
                .build();
        Execution saved = executionRepository.save(execution);
        log.info("Execution created id={}", saved.getId());
        return toResponse(saved);
    }

    public ExecutionDto.Response getExecutionById(UUID id) {
        return toResponse(findById(id));
    }

    public List<ExecutionDto.Response> getAllExecutions() {
        return executionRepository.findAll().stream().map(this::toResponse).collect(Collectors.toList());
    }

    public List<ExecutionDto.Response> getExecutionsByWorkflowId(UUID workflowId) {
        return executionRepository.findRecentByWorkflowId(workflowId).stream()
                .map(this::toResponse).collect(Collectors.toList());
    }

    public List<ExecutionDto.Response> getExecutionsByStatus(ExecutionStatus status) {
        return executionRepository.findByStatus(status).stream()
                .map(this::toResponse).collect(Collectors.toList());
    }

    public List<ExecutionDto.Response> getActiveExecutions() {
        return executionRepository.findAllActiveExecutions().stream()
                .map(this::toResponse).collect(Collectors.toList());
    }

    @Transactional
    public ExecutionDto.Response updateStatus(UUID id, ExecutionStatus status) {
        Execution execution = findById(id);
        execution.setStatus(status);
        if (status == ExecutionStatus.COMPLETED || status == ExecutionStatus.FAILED
                || status == ExecutionStatus.CANCELLED) {
            execution.setEndedAt(LocalDateTime.now());
        }
        appendLog(execution, "Status manually changed to " + status);
        return toResponse(executionRepository.save(execution));
    }

    @Transactional
    public ExecutionDto.Response cancelExecution(UUID id) {
        Execution execution = findById(id);
        if (execution.getStatus() == ExecutionStatus.COMPLETED
                || execution.getStatus() == ExecutionStatus.FAILED) {
            throw new IllegalStateException("Cannot cancel a " + execution.getStatus() + " execution");
        }
        execution.setStatus(ExecutionStatus.CANCELLED);
        execution.setEndedAt(LocalDateTime.now());
        appendLog(execution, "Execution CANCELLED");
        return toResponse(executionRepository.save(execution));
    }

    @Transactional
    public ExecutionDto.Response incrementRetry(UUID id) {
        Execution execution = findById(id);
        execution.setRetries(execution.getRetries() + 1);
        execution.setStatus(ExecutionStatus.RETRYING);
        appendLog(execution, "Manual retry queued (attempt #" + execution.getRetries() + ")");
        return toResponse(executionRepository.save(execution));
    }

    @Transactional
    public void appendLog(Execution execution, String message) {
        String ts  = LocalDateTime.now().toString().replace("T", " ").substring(0, 23);
        String cur = execution.getLogs() != null ? execution.getLogs() : "";
        execution.setLogs(cur + "[" + ts + "] " + message + "\n");
    }

    @Transactional
    public void save(Execution execution) {
        executionRepository.save(execution);
    }

    public Execution findById(UUID id) {
        return executionRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Execution not found: " + id));
    }

    public ExecutionDto.Response toResponse(Execution execution) {
        return ExecutionDto.Response.builder()
                .id(execution.getId())
                .workflowId(execution.getWorkflow().getId())
                .workflowVersion(execution.getWorkflowVersion())
                .status(execution.getStatus())
                .data(execution.getData())
                .logs(execution.getLogs())
                .currentStepId(execution.getCurrentStepId())
                .retries(execution.getRetries())
                .triggeredBy(execution.getTriggeredBy())
                .startedAt(execution.getStartedAt())
                .endedAt(execution.getEndedAt())
                .build();
    }
}
