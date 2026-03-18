package com.workflow.engine.controller;

import com.workflow.engine.dto.ApiResponse;
import com.workflow.engine.dto.WorkflowDto;
import com.workflow.engine.service.WorkflowService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/v1/workflows")
@RequiredArgsConstructor
public class WorkflowController {

    private final WorkflowService workflowService;

    @PostMapping
    public ResponseEntity<ApiResponse<WorkflowDto.Response>> createWorkflow(
            @Valid @RequestBody WorkflowDto.Request request) {
        WorkflowDto.Response response = workflowService.createWorkflow(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Workflow created successfully", response));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<WorkflowDto.Response>> getWorkflowById(@PathVariable UUID id) {
        WorkflowDto.Response response = workflowService.getWorkflowById(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<WorkflowDto.Response>>> getAllWorkflows(
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String name) {

        List<WorkflowDto.Response> workflows;

        if (name != null && !name.isBlank()) {
            workflows = workflowService.getWorkflowsByName(name);
        } else if (Boolean.TRUE.equals(active)) {
            workflows = workflowService.getActiveWorkflows();
        } else {
            workflows = workflowService.getAllWorkflows();
        }

        return ResponseEntity.ok(ApiResponse.success(workflows));
    }

    @GetMapping("/active/latest")
    public ResponseEntity<ApiResponse<WorkflowDto.Response>> getLatestActiveByName(
            @RequestParam String name) {
        WorkflowDto.Response response = workflowService.getLatestActiveByName(name);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<WorkflowDto.Response>> updateWorkflow(
            @PathVariable UUID id,
            @Valid @RequestBody WorkflowDto.Request request) {
        WorkflowDto.Response response = workflowService.updateWorkflow(id, request);
        return ResponseEntity.ok(ApiResponse.success("Workflow updated successfully", response));
    }

    @PatchMapping("/{id}/toggle-active")
    public ResponseEntity<ApiResponse<WorkflowDto.Response>> toggleActive(@PathVariable UUID id) {
        WorkflowDto.Response response = workflowService.toggleActive(id);
        return ResponseEntity.ok(ApiResponse.success("Workflow active status toggled", response));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteWorkflow(@PathVariable UUID id) {
        workflowService.deleteWorkflow(id);
        return ResponseEntity.ok(ApiResponse.success("Workflow deleted successfully", null));
    }
}
