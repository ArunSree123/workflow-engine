package com.workflow.engine.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.workflow.engine.dto.WorkflowDto;
import com.workflow.engine.entity.Workflow;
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

import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("WorkflowController Integration Tests")
class WorkflowControllerIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired WorkflowRepository workflowRepository;

    private Workflow savedWorkflow;

    @BeforeEach
    void setUp() {
        savedWorkflow = workflowRepository.save(Workflow.builder()
                .name("Integration Test Workflow")
                .version(1)
                .isActive(true)
                .build());
    }

    // ── POST /api/v1/workflows ────────────────────────────────────────────────

    @Test
    @DisplayName("POST /workflows: valid request returns 201 with body")
    void createWorkflow_returns201() throws Exception {
        WorkflowDto.Request request = WorkflowDto.Request.builder()
                .name("New Workflow")
                .version(1)
                .isActive(true)
                .build();

        mockMvc.perform(post("/api/v1/workflows")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.name").value("New Workflow"))
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.id").exists());
    }

    @Test
    @DisplayName("POST /workflows: duplicate name+version returns 409")
    void createWorkflow_duplicate_returns409() throws Exception {
        WorkflowDto.Request request = WorkflowDto.Request.builder()
                .name("Integration Test Workflow")
                .version(1)
                .isActive(true)
                .build();

        mockMvc.perform(post("/api/v1/workflows")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("POST /workflows: missing name returns 422")
    void createWorkflow_missingName_returns422() throws Exception {
        WorkflowDto.Request request = WorkflowDto.Request.builder()
                .version(1)
                .build();

        mockMvc.perform(post("/api/v1/workflows")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.data.name").exists());
    }

    // ── GET /api/v1/workflows ─────────────────────────────────────────────────

    @Test
    @DisplayName("GET /workflows: returns list")
    void getAllWorkflows_returnsList() throws Exception {
        mockMvc.perform(get("/api/v1/workflows"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data", hasSize(greaterThanOrEqualTo(1))));
    }

    @Test
    @DisplayName("GET /workflows?active=true: returns only active")
    void getActiveWorkflows_returnsOnlyActive() throws Exception {
        mockMvc.perform(get("/api/v1/workflows").param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].isActive", everyItem(is(true))));
    }

    @Test
    @DisplayName("GET /workflows/{id}: existing id returns 200")
    void getWorkflowById_found_returns200() throws Exception {
        mockMvc.perform(get("/api/v1/workflows/{id}", savedWorkflow.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(savedWorkflow.getId().toString()))
                .andExpect(jsonPath("$.data.name").value("Integration Test Workflow"));
    }

    @Test
    @DisplayName("GET /workflows/{id}: unknown id returns 404")
    void getWorkflowById_notFound_returns404() throws Exception {
        mockMvc.perform(get("/api/v1/workflows/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
    }

    // ── PUT /api/v1/workflows/{id} ────────────────────────────────────────────

    @Test
    @DisplayName("PUT /workflows/{id}: valid update returns 200 with updated data")
    void updateWorkflow_returns200() throws Exception {
        WorkflowDto.Request updateRequest = WorkflowDto.Request.builder()
                .name("Updated Workflow")
                .version(2)
                .isActive(false)
                .build();

        mockMvc.perform(put("/api/v1/workflows/{id}", savedWorkflow.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Updated Workflow"))
                .andExpect(jsonPath("$.data.version").value(2))
                .andExpect(jsonPath("$.data.isActive").value(false));
    }

    // ── PATCH /api/v1/workflows/{id}/toggle-active ────────────────────────────

    @Test
    @DisplayName("PATCH /workflows/{id}/toggle-active: flips isActive flag")
    void toggleActive_flipsFlag() throws Exception {
        mockMvc.perform(patch("/api/v1/workflows/{id}/toggle-active", savedWorkflow.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isActive").value(false)); // was true → now false
    }

    // ── DELETE /api/v1/workflows/{id} ─────────────────────────────────────────

    @Test
    @DisplayName("DELETE /workflows/{id}: returns 200 and workflow is gone")
    void deleteWorkflow_returns200() throws Exception {
        mockMvc.perform(delete("/api/v1/workflows/{id}", savedWorkflow.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/v1/workflows/{id}", savedWorkflow.getId()))
                .andExpect(status().isNotFound());
    }
}
