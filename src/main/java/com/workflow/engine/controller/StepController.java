package com.workflow.engine.controller;

import com.workflow.engine.dto.ApiResponse;
import com.workflow.engine.dto.StepDto;
import com.workflow.engine.service.StepService;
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
@RequestMapping("/api/v1/steps")
@RequiredArgsConstructor
public class StepController {

    private final StepService stepService;

    @PostMapping
    public ResponseEntity<ApiResponse<StepDto.Response>> createStep(
            @Valid @RequestBody StepDto.Request request) {
        StepDto.Response response = stepService.createStep(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Step created successfully", response));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<StepDto.Response>> getStepById(@PathVariable UUID id) {
        StepDto.Response response = stepService.getStepById(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<StepDto.Response>>> getSteps(
            @RequestParam(required = false) UUID workflowId) {

        List<StepDto.Response> steps = (workflowId != null)
                ? stepService.getStepsByWorkflowId(workflowId)
                : stepService.getAllSteps();

        return ResponseEntity.ok(ApiResponse.success(steps));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<StepDto.Response>> updateStep(
            @PathVariable UUID id,
            @Valid @RequestBody StepDto.Request request) {
        StepDto.Response response = stepService.updateStep(id, request);
        return ResponseEntity.ok(ApiResponse.success("Step updated successfully", response));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteStep(@PathVariable UUID id) {
        stepService.deleteStep(id);
        return ResponseEntity.ok(ApiResponse.success("Step deleted successfully", null));
    }

    @DeleteMapping("/workflow/{workflowId}")
    public ResponseEntity<ApiResponse<Void>> deleteAllByWorkflow(@PathVariable UUID workflowId) {
        stepService.deleteAllByWorkflowId(workflowId);
        return ResponseEntity.ok(ApiResponse.success("All steps deleted for workflow", null));
    }
}
