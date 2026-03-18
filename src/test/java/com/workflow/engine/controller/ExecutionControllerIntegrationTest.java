package com.workflow.engine.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.workflow.engine.dto.ExecutionDto;
import com.workflow.engine.entity.Execution;
import com.workflow.engine.entity.Rule;
import com.workflow.engine.entity.Step;
import com.workflow.engine.entity.Workflow;
import com.workflow.engine.enums.ExecutionStatus;
import com.workflow.engine.enums.StepType;
import com.workflow.engine.repository.ExecutionRepository;
import com.workflow.engine.repository.RuleRepository;
import com.workflow.engine.repository.StepRepository;
import com.workflow.engine.repository.WorkflowRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("ExecutionController Integration Tests")
class ExecutionControllerIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired WorkflowRepository workflowRepository;
    @Autowired StepRepository stepRepository;
    @Autowired RuleRepository ruleRepository;
    @Autowired ExecutionRepository executionRepository;

    private Workflow workflow;

    @BeforeEach
    void setUp() {
        // Build a minimal 2-step workflow: START → END
        workflow = workflowRepository.save(Workflow.builder()
                .name("Exec Test Workflow")
                .version(1)
                .isActive(true)
                .build());

        Step start = stepRepository.save(Step.builder()
                .workflow(workflow).name("Start").stepType(StepType.START).stepOrder(1).build());
        Step end = stepRepository.save(Step.builder()
                .workflow(workflow).name("End").stepType(StepType.END).stepOrder(2).build());

        ruleRepository.save(Rule.builder()
                .step(start).condition("DEFAULT").nextStepId(end.getId()).priority(0).build());

        workflow.setStartStepId(start.getId());
        workflow = workflowRepository.save(workflow);
    }

    // ── POST /trigger (sync) ──────────────────────────────────────────────────

    @Test
    @DisplayName("POST /trigger: valid request runs and returns COMPLETED")
    void triggerSync_validWorkflow_completesSuccessfully() throws Exception {
        ExecutionDto.TriggerRequest request = ExecutionDto.TriggerRequest.builder()
                .workflowId(workflow.getId())
                .triggeredBy("test-user")
                .data("{\"amount\": 200}")
                .build();

        mockMvc.perform(post("/api/v1/executions/trigger")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.workflowId").value(workflow.getId().toString()))
                .andExpect(jsonPath("$.data.triggeredBy").value("test-user"))
                .andExpect(jsonPath("$.data.endedAt").exists());
    }

    @Test
    @DisplayName("POST /trigger: inactive workflow returns 400")
    void triggerSync_inactiveWorkflow_returns400() throws Exception {
        workflow.setIsActive(false);
        workflowRepository.save(workflow);

        ExecutionDto.TriggerRequest request = ExecutionDto.TriggerRequest.builder()
                .workflowId(workflow.getId())
                .triggeredBy("test-user")
                .build();

        mockMvc.perform(post("/api/v1/executions/trigger")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    // ── POST /trigger/async ───────────────────────────────────────────────────

    @Test
    @DisplayName("POST /trigger/async: returns 202 Accepted with PENDING status")
    void triggerAsync_returns202() throws Exception {
        ExecutionDto.TriggerRequest request = ExecutionDto.TriggerRequest.builder()
                .workflowId(workflow.getId())
                .triggeredBy("async-user")
                .build();

        mockMvc.perform(post("/api/v1/executions/trigger/async")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    // ── GET /executions ───────────────────────────────────────────────────────

    @Test
    @DisplayName("GET /executions/{id}: returns execution details")
    void getExecutionById_found() throws Exception {
        Execution saved = executionRepository.save(Execution.builder()
                .workflow(workflow)
                .workflowVersion(1)
                .status(ExecutionStatus.COMPLETED)
                .triggeredBy("user")
                .retries(0)
                .build());

        mockMvc.perform(get("/api/v1/executions/{id}", saved.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(saved.getId().toString()))
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));
    }

    @Test
    @DisplayName("GET /executions?status=COMPLETED: filters by status")
    void getExecutions_filteredByStatus() throws Exception {
        executionRepository.save(Execution.builder()
                .workflow(workflow).workflowVersion(1)
                .status(ExecutionStatus.COMPLETED).triggeredBy("u1").retries(0).build());
        executionRepository.save(Execution.builder()
                .workflow(workflow).workflowVersion(1)
                .status(ExecutionStatus.FAILED).triggeredBy("u2").retries(0).build());

        mockMvc.perform(get("/api/v1/executions").param("status", "COMPLETED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].status", everyItem(is("COMPLETED"))));
    }

    // ── PATCH /cancel ─────────────────────────────────────────────────────────

    @Test
    @DisplayName("PATCH /executions/{id}/cancel: PENDING becomes CANCELLED")
    void cancelExecution_pendingToCancelled() throws Exception {
        Execution pending = executionRepository.save(Execution.builder()
                .workflow(workflow).workflowVersion(1)
                .status(ExecutionStatus.PENDING).triggeredBy("user").retries(0).build());

        mockMvc.perform(patch("/api/v1/executions/{id}/cancel", pending.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }
}
