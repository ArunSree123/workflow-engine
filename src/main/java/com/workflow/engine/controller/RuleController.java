package com.workflow.engine.controller;

import com.workflow.engine.dto.ApiResponse;
import com.workflow.engine.dto.RuleDto;
import com.workflow.engine.service.RuleService;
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
@RequestMapping("/api/v1/rules")
@RequiredArgsConstructor
public class RuleController {

    private final RuleService ruleService;

    @PostMapping
    public ResponseEntity<ApiResponse<RuleDto.Response>> createRule(
            @Valid @RequestBody RuleDto.Request request) {
        RuleDto.Response response = ruleService.createRule(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Rule created successfully", response));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<RuleDto.Response>> getRuleById(@PathVariable UUID id) {
        RuleDto.Response response = ruleService.getRuleById(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<RuleDto.Response>>> getRules(
            @RequestParam(required = false) UUID stepId) {

        List<RuleDto.Response> rules = (stepId != null)
                ? ruleService.getRulesByStepId(stepId)
                : ruleService.getAllRules();

        return ResponseEntity.ok(ApiResponse.success(rules));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<RuleDto.Response>> updateRule(
            @PathVariable UUID id,
            @Valid @RequestBody RuleDto.Request request) {
        RuleDto.Response response = ruleService.updateRule(id, request);
        return ResponseEntity.ok(ApiResponse.success("Rule updated successfully", response));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteRule(@PathVariable UUID id) {
        ruleService.deleteRule(id);
        return ResponseEntity.ok(ApiResponse.success("Rule deleted successfully", null));
    }

    @DeleteMapping("/step/{stepId}")
    public ResponseEntity<ApiResponse<Void>> deleteAllByStep(@PathVariable UUID stepId) {
        ruleService.deleteAllByStepId(stepId);
        return ResponseEntity.ok(ApiResponse.success("All rules deleted for step", null));
    }
}
