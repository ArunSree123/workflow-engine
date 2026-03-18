package com.workflow.engine.service;

import com.workflow.engine.dto.StepDto;
import com.workflow.engine.entity.Step;
import com.workflow.engine.entity.Workflow;
import com.workflow.engine.enums.StepType;
import com.workflow.engine.repository.StepRepository;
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
@DisplayName("StepService Unit Tests")
class StepServiceTest {

    @Mock private StepRepository stepRepository;
    @Mock private WorkflowService workflowService;

    @InjectMocks
    private StepService stepService;

    private Workflow workflow;
    private Step step;
    private StepDto.Request request;

    @BeforeEach
    void setUp() {
        workflow = Workflow.builder()
                .id(UUID.randomUUID())
                .name("Test Workflow")
                .version(1)
                .isActive(true)
                .build();

        step = Step.builder()
                .id(UUID.randomUUID())
                .workflow(workflow)
                .name("My Step")
                .stepType(StepType.TASK)
                .stepOrder(1)
                .build();

        request = StepDto.Request.builder()
                .workflowId(workflow.getId())
                .name("My Step")
                .stepType(StepType.TASK)
                .stepOrder(1)
                .build();
    }

    @Test
    @DisplayName("createStep: valid request saves and returns response")
    void createStep_success() {
        when(workflowService.findById(workflow.getId())).thenReturn(workflow);
        when(stepRepository.save(any(Step.class))).thenReturn(step);

        StepDto.Response response = stepService.createStep(request);

        assertThat(response).isNotNull();
        assertThat(response.getName()).isEqualTo("My Step");
        assertThat(response.getStepType()).isEqualTo(StepType.TASK);
        verify(stepRepository).save(any(Step.class));
    }

    @Test
    @DisplayName("getStepById: found returns response")
    void getStepById_found() {
        when(stepRepository.findById(step.getId())).thenReturn(Optional.of(step));

        StepDto.Response response = stepService.getStepById(step.getId());

        assertThat(response.getId()).isEqualTo(step.getId());
    }

    @Test
    @DisplayName("getStepById: not found throws EntityNotFoundException")
    void getStepById_notFound_throws() {
        UUID id = UUID.randomUUID();
        when(stepRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> stepService.getStepById(id))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    @DisplayName("getStepsByWorkflowId: returns ordered list")
    void getStepsByWorkflowId_returnsList() {
        when(stepRepository.findByWorkflowIdOrderByStepOrderAsc(workflow.getId()))
                .thenReturn(List.of(step));

        List<StepDto.Response> results = stepService.getStepsByWorkflowId(workflow.getId());

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getWorkflowId()).isEqualTo(workflow.getId());
    }

    @Test
    @DisplayName("updateStep: fields update correctly")
    void updateStep_updatesFields() {
        StepDto.Request updateReq = StepDto.Request.builder()
                .workflowId(workflow.getId())
                .name("Updated Step")
                .stepType(StepType.DECISION)
                .stepOrder(2)
                .metadata("{\"key\":\"value\"}")
                .build();

        Step updated = Step.builder()
                .id(step.getId()).workflow(workflow)
                .name("Updated Step").stepType(StepType.DECISION)
                .stepOrder(2).metadata("{\"key\":\"value\"}")
                .build();

        when(stepRepository.findById(step.getId())).thenReturn(Optional.of(step));
        when(stepRepository.save(any())).thenReturn(updated);

        StepDto.Response response = stepService.updateStep(step.getId(), updateReq);

        assertThat(response.getName()).isEqualTo("Updated Step");
        assertThat(response.getStepType()).isEqualTo(StepType.DECISION);
        assertThat(response.getStepOrder()).isEqualTo(2);
    }

    @Test
    @DisplayName("deleteStep: calls repository delete")
    void deleteStep_callsDelete() {
        when(stepRepository.findById(step.getId())).thenReturn(Optional.of(step));

        stepService.deleteStep(step.getId());

        verify(stepRepository).delete(step);
    }

    @Test
    @DisplayName("deleteAllByWorkflowId: delegates to repository")
    void deleteAllByWorkflowId_delegates() {
        stepService.deleteAllByWorkflowId(workflow.getId());

        verify(stepRepository).deleteAllByWorkflowId(workflow.getId());
    }
}
