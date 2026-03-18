package com.workflow.engine.service;

import com.workflow.engine.dto.ExecutionDto;
import com.workflow.engine.entity.Execution;
import com.workflow.engine.entity.Workflow;
import com.workflow.engine.enums.ExecutionStatus;
import com.workflow.engine.repository.ExecutionRepository;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ExecutionService Unit Tests")
class ExecutionServiceTest {

    @Mock private ExecutionRepository executionRepository;
    @Mock private WorkflowService workflowService;

    @InjectMocks
    private ExecutionService executionService;

    private Workflow activeWorkflow;
    private Execution sampleExecution;

    @BeforeEach
    void setUp() {
        activeWorkflow = Workflow.builder()
                .id(UUID.randomUUID())
                .name("My Workflow")
                .version(1)
                .isActive(true)
                .build();

        sampleExecution = Execution.builder()
                .id(UUID.randomUUID())
                .workflow(activeWorkflow)
                .workflowVersion(1)
                .status(ExecutionStatus.PENDING)
                .triggeredBy("user@example.com")
                .retries(0)
                .build();
    }

    // ── Create ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("createExecution: active workflow creates PENDING execution")
    void createExecution_activeWorkflow_success() {
        ExecutionDto.TriggerRequest request = ExecutionDto.TriggerRequest.builder()
                .workflowId(activeWorkflow.getId())
                .triggeredBy("user@example.com")
                .data("{\"amount\": 500}")
                .build();

        when(workflowService.findById(activeWorkflow.getId())).thenReturn(activeWorkflow);
        when(executionRepository.save(any(Execution.class))).thenReturn(sampleExecution);

        ExecutionDto.Response response = executionService.createExecution(request);

        assertThat(response).isNotNull();
        assertThat(response.getStatus()).isEqualTo(ExecutionStatus.PENDING);
        assertThat(response.getTriggeredBy()).isEqualTo("user@example.com");
        verify(executionRepository).save(any(Execution.class));
    }

    @Test
    @DisplayName("createExecution: inactive workflow throws IllegalStateException")
    void createExecution_inactiveWorkflow_throws() {
        activeWorkflow.setIsActive(false);

        ExecutionDto.TriggerRequest request = ExecutionDto.TriggerRequest.builder()
                .workflowId(activeWorkflow.getId())
                .triggeredBy("user@example.com")
                .build();

        when(workflowService.findById(activeWorkflow.getId())).thenReturn(activeWorkflow);

        assertThatThrownBy(() -> executionService.createExecution(request))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not active");
    }

    // ── Read ──────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("getExecutionById: found returns response")
    void getExecutionById_found() {
        when(executionRepository.findById(sampleExecution.getId()))
                .thenReturn(Optional.of(sampleExecution));

        ExecutionDto.Response response = executionService.getExecutionById(sampleExecution.getId());

        assertThat(response.getId()).isEqualTo(sampleExecution.getId());
    }

    @Test
    @DisplayName("getExecutionById: not found throws EntityNotFoundException")
    void getExecutionById_notFound() {
        UUID id = UUID.randomUUID();
        when(executionRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> executionService.getExecutionById(id))
                .isInstanceOf(EntityNotFoundException.class);
    }

    // ── Status ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("updateStatus: COMPLETED sets endedAt")
    void updateStatus_completed_setsEndedAt() {
        when(executionRepository.findById(sampleExecution.getId()))
                .thenReturn(Optional.of(sampleExecution));
        when(executionRepository.save(any())).thenReturn(sampleExecution);

        executionService.updateStatus(sampleExecution.getId(), ExecutionStatus.COMPLETED);

        assertThat(sampleExecution.getEndedAt()).isNotNull();
        assertThat(sampleExecution.getStatus()).isEqualTo(ExecutionStatus.COMPLETED);
    }

    @Test
    @DisplayName("cancelExecution: PENDING execution becomes CANCELLED")
    void cancelExecution_pendingBecomeCancelled() {
        when(executionRepository.findById(sampleExecution.getId()))
                .thenReturn(Optional.of(sampleExecution));
        when(executionRepository.save(any())).thenReturn(sampleExecution);

        ExecutionDto.Response response = executionService.cancelExecution(sampleExecution.getId());

        assertThat(sampleExecution.getStatus()).isEqualTo(ExecutionStatus.CANCELLED);
        assertThat(sampleExecution.getEndedAt()).isNotNull();
    }

    @Test
    @DisplayName("cancelExecution: already COMPLETED throws IllegalStateException")
    void cancelExecution_alreadyCompleted_throws() {
        sampleExecution.setStatus(ExecutionStatus.COMPLETED);

        when(executionRepository.findById(sampleExecution.getId()))
                .thenReturn(Optional.of(sampleExecution));

        assertThatThrownBy(() -> executionService.cancelExecution(sampleExecution.getId()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Cannot cancel");
    }

    // ── Retry ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("incrementRetry: bumps retry counter and sets RETRYING status")
    void incrementRetry_bumpsCounterAndStatus() {
        when(executionRepository.findById(sampleExecution.getId()))
                .thenReturn(Optional.of(sampleExecution));
        when(executionRepository.save(any())).thenReturn(sampleExecution);

        executionService.incrementRetry(sampleExecution.getId());

        assertThat(sampleExecution.getRetries()).isEqualTo(1);
        assertThat(sampleExecution.getStatus()).isEqualTo(ExecutionStatus.RETRYING);
    }

    // ── Logs ──────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("appendLog: appends timestamped entry to existing logs")
    void appendLog_appendsEntry() {
        sampleExecution.setLogs("existing log\n");

        executionService.appendLog(sampleExecution, "new entry");

        assertThat(sampleExecution.getLogs()).contains("existing log");
        assertThat(sampleExecution.getLogs()).contains("new entry");
    }

    @Test
    @DisplayName("appendLog: handles null logs gracefully")
    void appendLog_nullLogs_handledGracefully() {
        sampleExecution.setLogs(null);

        assertThatCode(() -> executionService.appendLog(sampleExecution, "first entry"))
                .doesNotThrowAnyException();

        assertThat(sampleExecution.getLogs()).contains("first entry");
    }

    // ── List queries ──────────────────────────────────────────────────────────

    @Test
    @DisplayName("getActiveExecutions: delegates to repository query")
    void getActiveExecutions_delegatesToRepository() {
        when(executionRepository.findAllActiveExecutions()).thenReturn(List.of(sampleExecution));

        List<ExecutionDto.Response> results = executionService.getActiveExecutions();

        assertThat(results).hasSize(1);
        verify(executionRepository).findAllActiveExecutions();
    }
}
