package com.workflow.engine.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.workflow.engine.enums.ExecutionStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

public class ExecutionDto {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TriggerRequest {

        @NotNull(message = "Workflow ID is required")
        private UUID workflowId;

        private String data;

        @NotBlank(message = "TriggeredBy is required")
        private String triggeredBy;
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
        private Integer workflowVersion;
        private ExecutionStatus status;
        private String data;
        private String logs;
        private UUID currentStepId;
        private Integer retries;
        private String triggeredBy;
        private LocalDateTime startedAt;
        private LocalDateTime endedAt;
    }
}
