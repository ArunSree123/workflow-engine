package com.workflow.engine.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public class WorkflowDto {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Request {

        @NotBlank(message = "Workflow name is required")
        private String name;

        @NotNull(message = "Version is required")
        @Min(value = 1, message = "Version must be at least 1")
        private Integer version;

        private Boolean isActive;

        private String inputSchema;

        private UUID startStepId;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Response {
        private UUID id;
        private String name;
        private Integer version;
        private Boolean isActive;
        private String inputSchema;
        private UUID startStepId;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
        private List<StepDto.Response> steps;
    }
}
