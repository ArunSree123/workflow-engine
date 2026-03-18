package com.workflow.engine.service;

import com.workflow.engine.dto.WorkflowDto;
import com.workflow.engine.entity.Workflow;
import com.workflow.engine.repository.WorkflowRepository;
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
public class WorkflowService {

    private final WorkflowRepository workflowRepository;

    @Transactional
    public WorkflowDto.Response createWorkflow(WorkflowDto.Request request) {
        log.info("Creating workflow: name={}, version={}", request.getName(), request.getVersion());

        if (workflowRepository.existsByNameAndVersion(request.getName(), request.getVersion())) {
            throw new IllegalArgumentException(
                    "Workflow with name '" + request.getName() + "' and version " + request.getVersion() + " already exists");
        }

        Workflow workflow = Workflow.builder()
                .name(request.getName())
                .version(request.getVersion())
                .isActive(request.getIsActive() != null ? request.getIsActive() : true)
                .inputSchema(request.getInputSchema())
                .startStepId(request.getStartStepId())
                .build();

        Workflow saved = workflowRepository.save(workflow);
        log.info("Workflow created with id={}", saved.getId());
        return toResponse(saved);
    }

    public WorkflowDto.Response getWorkflowById(UUID id) {
        Workflow workflow = findById(id);
        return toResponse(workflow);
    }

    public List<WorkflowDto.Response> getAllWorkflows() {
        return workflowRepository.findAll().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    public List<WorkflowDto.Response> getActiveWorkflows() {
        return workflowRepository.findByIsActiveTrue().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    public List<WorkflowDto.Response> getWorkflowsByName(String name) {
        return workflowRepository.findAllVersionsByName(name).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    public WorkflowDto.Response getLatestActiveByName(String name) {
        Workflow workflow = workflowRepository.findLatestActiveByName(name)
                .orElseThrow(() -> new EntityNotFoundException("No active workflow found with name: " + name));
        return toResponse(workflow);
    }

    @Transactional
    public WorkflowDto.Response updateWorkflow(UUID id, WorkflowDto.Request request) {
        log.info("Updating workflow id={}", id);
        Workflow workflow = findById(id);

        if (!workflow.getName().equals(request.getName()) || !workflow.getVersion().equals(request.getVersion())) {
            if (workflowRepository.existsByNameAndVersion(request.getName(), request.getVersion())) {
                throw new IllegalArgumentException(
                        "Workflow with name '" + request.getName() + "' and version " + request.getVersion() + " already exists");
            }
        }

        workflow.setName(request.getName());
        workflow.setVersion(request.getVersion());
        workflow.setIsActive(request.getIsActive() != null ? request.getIsActive() : workflow.getIsActive());
        workflow.setInputSchema(request.getInputSchema());
        workflow.setStartStepId(request.getStartStepId());

        Workflow updated = workflowRepository.save(workflow);
        log.info("Workflow updated id={}", updated.getId());
        return toResponse(updated);
    }

    @Transactional
    public WorkflowDto.Response toggleActive(UUID id) {
        Workflow workflow = findById(id);
        workflow.setIsActive(!workflow.getIsActive());
        Workflow updated = workflowRepository.save(workflow);
        log.info("Workflow id={} isActive toggled to {}", id, updated.getIsActive());
        return toResponse(updated);
    }

    @Transactional
    public void deleteWorkflow(UUID id) {
        log.info("Deleting workflow id={}", id);
        Workflow workflow = findById(id);
        workflowRepository.delete(workflow);
    }

    public Workflow findById(UUID id) {
        return workflowRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Workflow not found with id: " + id));
    }

    private WorkflowDto.Response toResponse(Workflow workflow) {
        return WorkflowDto.Response.builder()
                .id(workflow.getId())
                .name(workflow.getName())
                .version(workflow.getVersion())
                .isActive(workflow.getIsActive())
                .inputSchema(workflow.getInputSchema())
                .startStepId(workflow.getStartStepId())
                .createdAt(workflow.getCreatedAt())
                .updatedAt(workflow.getUpdatedAt())
                .build();
    }
}
