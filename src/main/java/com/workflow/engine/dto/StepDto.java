package com.workflow.engine.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.workflow.engine.enums.StepType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public class StepDto {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Request {

        @NotNull(message = "Workflow ID is required")
        private UUID workflowId;

        @NotBlank(message = "Step name is required")
        private String name;

        @NotNull(message = "Step type is required")
        private StepType stepType;

        @NotNull(message = "Step order is required")
        private Integer stepOrder;

        private String metadata;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Response {
        private UUID id;
        private UUID workflowId;
        private String name;
        private StepType stepType;
        private Integer stepOrder;
        private String metadata;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
        private List<RuleDto.Response> rules;
    }
}
