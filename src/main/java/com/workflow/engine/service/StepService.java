package com.workflow.engine.service;

import com.workflow.engine.dto.StepDto;
import com.workflow.engine.entity.Step;
import com.workflow.engine.entity.Workflow;
import com.workflow.engine.repository.StepRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StepService {

    private final StepRepository stepRepository;
    private final WorkflowService workflowService;

    @Transactional
    public StepDto.Response createStep(StepDto.Request request) {
        log.info("Creating step: name={}, workflowId={}", request.getName(), request.getWorkflowId());

        Workflow workflow = workflowService.findById(request.getWorkflowId());

        Step step = Step.builder()
                .workflow(workflow)
                .name(request.getName())
                .stepType(request.getStepType())
                .stepOrder(request.getStepOrder())
                .metadata(request.getMetadata())
                .build();

        Step saved = stepRepository.save(step);
        log.info("Step created with id={}", saved.getId());
        return toResponse(saved);
    }

    public StepDto.Response getStepById(UUID id) {
        return toResponse(findById(id));
    }

    public List<StepDto.Response> getStepsByWorkflowId(UUID workflowId) {
        return stepRepository.findByWorkflowIdOrderByStepOrderAsc(workflowId).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    public List<StepDto.Response> getAllSteps() {
        return stepRepository.findAll().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public StepDto.Response updateStep(UUID id, StepDto.Request request) {
        log.info("Updating step id={}", id);
        Step step = findById(id);

        if (!step.getWorkflow().getId().equals(request.getWorkflowId())) {
            Workflow workflow = workflowService.findById(request.getWorkflowId());
            step.setWorkflow(workflow);
        }

        step.setName(request.getName());
        step.setStepType(request.getStepType());
        step.setStepOrder(request.getStepOrder());
        step.setMetadata(request.getMetadata());

        Step updated = stepRepository.save(step);
        log.info("Step updated id={}", updated.getId());
        return toResponse(updated);
    }

    @Transactional
    public void deleteStep(UUID id) {
        log.info("Deleting step id={}", id);
        Step step = findById(id);
        stepRepository.delete(step);
    }

    @Transactional
    public void deleteAllByWorkflowId(UUID workflowId) {
        stepRepository.deleteAllByWorkflowId(workflowId);
    }

    public Step findById(UUID id) {
        return stepRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Step not found with id: " + id));
    }

    public StepDto.Response toResponse(Step step) {
        return StepDto.Response.builder()
                .id(step.getId())
                .workflowId(step.getWorkflow().getId())
                .name(step.getName())
                .stepType(step.getStepType())
                .stepOrder(step.getStepOrder())
                .metadata(step.getMetadata())
                .createdAt(step.getCreatedAt())
                .updatedAt(step.getUpdatedAt())
                .build();
    }
}
