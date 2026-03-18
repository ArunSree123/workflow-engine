package com.workflow.engine.controller;

import com.workflow.engine.async.AsyncWorkflowLauncher;
import com.workflow.engine.dto.ApiResponse;
import com.workflow.engine.dto.ExecutionDto;
import com.workflow.engine.engine.WorkflowExecutor;
import com.workflow.engine.enums.ExecutionStatus;
import com.workflow.engine.service.ExecutionService;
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
@RequestMapping("/api/v1/executions")
@RequiredArgsConstructor
public class ExecutionController {

    private final ExecutionService       executionService;
    private final WorkflowExecutor       workflowExecutor;
    private final AsyncWorkflowLauncher  asyncWorkflowLauncher;

    /** Synchronous — blocks until execution finishes, returns final state. */
    @PostMapping("/trigger")
    public ResponseEntity<ApiResponse<ExecutionDto.Response>> triggerSync(
            @Valid @RequestBody ExecutionDto.TriggerRequest request) {

        ExecutionDto.Response created = executionService.createExecution(request);
        log.info("[SYNC] Execution triggered: id={}", created.getId());
        workflowExecutor.execute(created.getId());
        ExecutionDto.Response result = executionService.getExecutionById(created.getId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Execution completed", result));
    }

    /** Async — returns 202 immediately; poll GET /{id} for final status. */
    @PostMapping("/trigger/async")
    public ResponseEntity<ApiResponse<ExecutionDto.Response>> triggerAsync(
            @Valid @RequestBody ExecutionDto.TriggerRequest request) {

        ExecutionDto.Response created = executionService.createExecution(request);
        log.info("[ASYNC] Execution queued: id={}", created.getId());
        asyncWorkflowLauncher.launchAsync(created.getId());
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.success("Execution queued", created));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ExecutionDto.Response>> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(executionService.getExecutionById(id)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ExecutionDto.Response>>> list(
            @RequestParam(required = false) UUID workflowId,
            @RequestParam(required = false) ExecutionStatus status,
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly) {

        List<ExecutionDto.Response> result;
        if (activeOnly) {
            result = executionService.getActiveExecutions();
        } else if (workflowId != null) {
            result = executionService.getExecutionsByWorkflowId(workflowId);
        } else if (status != null) {
            result = executionService.getExecutionsByStatus(status);
        } else {
            result = executionService.getAllExecutions();
        }
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @PatchMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<ExecutionDto.Response>> cancel(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Cancelled",
                executionService.cancelExecution(id)));
    }

    @PatchMapping("/{id}/retry")
    public ResponseEntity<ApiResponse<ExecutionDto.Response>> retry(@PathVariable UUID id) {
        executionService.incrementRetry(id);
        asyncWorkflowLauncher.launchAsync(id);
        return ResponseEntity.accepted()
                .body(ApiResponse.success("Retry queued",
                        executionService.getExecutionById(id)));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<ApiResponse<ExecutionDto.Response>> updateStatus(
            @PathVariable UUID id, @RequestParam ExecutionStatus status) {
        return ResponseEntity.ok(ApiResponse.success("Status updated",
                executionService.updateStatus(id, status)));
    }
}
