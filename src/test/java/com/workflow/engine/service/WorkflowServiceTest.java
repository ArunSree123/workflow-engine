package com.workflow.engine.service;

import com.workflow.engine.dto.WorkflowDto;
import com.workflow.engine.entity.Workflow;
import com.workflow.engine.repository.WorkflowRepository;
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
@DisplayName("WorkflowService Unit Tests")
class WorkflowServiceTest {

    @Mock
    private WorkflowRepository workflowRepository;

    @InjectMocks
    private WorkflowService workflowService;

    private Workflow sampleWorkflow;
    private WorkflowDto.Request sampleRequest;

    @BeforeEach
    void setUp() {
        sampleWorkflow = Workflow.builder()
                .id(UUID.randomUUID())
                .name("Test Workflow")
                .version(1)
                .isActive(true)
                .build();

        sampleRequest = WorkflowDto.Request.builder()
                .name("Test Workflow")
                .version(1)
                .isActive(true)
                .build();
    }

    // ── Create ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("createWorkflow: happy path returns populated response")
    void createWorkflow_success() {
        when(workflowRepository.existsByNameAndVersion("Test Workflow", 1)).thenReturn(false);
        when(workflowRepository.save(any(Workflow.class))).thenReturn(sampleWorkflow);

        WorkflowDto.Response response = workflowService.createWorkflow(sampleRequest);

        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(sampleWorkflow.getId());
        assertThat(response.getName()).isEqualTo("Test Workflow");
        assertThat(response.getVersion()).isEqualTo(1);
        assertThat(response.getIsActive()).isTrue();
        verify(workflowRepository).save(any(Workflow.class));
    }

    @Test
    @DisplayName("createWorkflow: duplicate name+version throws IllegalArgumentException")
    void createWorkflow_duplicateNameVersion_throws() {
        when(workflowRepository.existsByNameAndVersion("Test Workflow", 1)).thenReturn(true);

        assertThatThrownBy(() -> workflowService.createWorkflow(sampleRequest))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists");

        verify(workflowRepository, never()).save(any());
    }

    // ── Read ──────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("getWorkflowById: existing id returns response")
    void getWorkflowById_found() {
        when(workflowRepository.findById(sampleWorkflow.getId()))
                .thenReturn(Optional.of(sampleWorkflow));

        WorkflowDto.Response response = workflowService.getWorkflowById(sampleWorkflow.getId());

        assertThat(response.getId()).isEqualTo(sampleWorkflow.getId());
    }

    @Test
    @DisplayName("getWorkflowById: unknown id throws EntityNotFoundException")
    void getWorkflowById_notFound_throws() {
        UUID unknownId = UUID.randomUUID();
        when(workflowRepository.findById(unknownId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> workflowService.getWorkflowById(unknownId))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining(unknownId.toString());
    }

    @Test
    @DisplayName("getActiveWorkflows: delegates to repository and maps results")
    void getActiveWorkflows_returnsList() {
        when(workflowRepository.findByIsActiveTrue()).thenReturn(List.of(sampleWorkflow));

        List<WorkflowDto.Response> results = workflowService.getActiveWorkflows();

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getIsActive()).isTrue();
    }

    // ── Update ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("updateWorkflow: changes persist and response reflects new values")
    void updateWorkflow_success() {
        WorkflowDto.Request updateRequest = WorkflowDto.Request.builder()
                .name("Updated Workflow")
                .version(2)
                .isActive(false)
                .build();

        Workflow updated = Workflow.builder()
                .id(sampleWorkflow.getId())
                .name("Updated Workflow")
                .version(2)
                .isActive(false)
                .build();

        when(workflowRepository.findById(sampleWorkflow.getId()))
                .thenReturn(Optional.of(sampleWorkflow));
        when(workflowRepository.existsByNameAndVersion("Updated Workflow", 2)).thenReturn(false);
        when(workflowRepository.save(any(Workflow.class))).thenReturn(updated);

        WorkflowDto.Response response = workflowService.updateWorkflow(sampleWorkflow.getId(), updateRequest);

        assertThat(response.getName()).isEqualTo("Updated Workflow");
        assertThat(response.getVersion()).isEqualTo(2);
        assertThat(response.getIsActive()).isFalse();
    }

    // ── Toggle ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("toggleActive: flips isActive flag")
    void toggleActive_flipsFlag() {
        Workflow toggled = Workflow.builder()
                .id(sampleWorkflow.getId())
                .name(sampleWorkflow.getName())
                .version(sampleWorkflow.getVersion())
                .isActive(false)
                .build();

        when(workflowRepository.findById(sampleWorkflow.getId()))
                .thenReturn(Optional.of(sampleWorkflow));
        when(workflowRepository.save(any(Workflow.class))).thenReturn(toggled);

        WorkflowDto.Response response = workflowService.toggleActive(sampleWorkflow.getId());

        assertThat(response.getIsActive()).isFalse();
    }

    // ── Delete ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("deleteWorkflow: calls repository delete once")
    void deleteWorkflow_callsRepositoryDelete() {
        when(workflowRepository.findById(sampleWorkflow.getId()))
                .thenReturn(Optional.of(sampleWorkflow));

        workflowService.deleteWorkflow(sampleWorkflow.getId());

        verify(workflowRepository).delete(sampleWorkflow);
    }
}
