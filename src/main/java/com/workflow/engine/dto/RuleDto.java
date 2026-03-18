package com.workflow.engine.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

public class RuleDto {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Request {

        @NotNull(message = "Step ID is required")
        private UUID stepId;

        @NotBlank(message = "Condition is required")
        private String condition;

        private UUID nextStepId;

        private Integer priority;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Response {
        private UUID id;
        private UUID stepId;
        private String condition;
        private UUID nextStepId;
        private Integer priority;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }
}
