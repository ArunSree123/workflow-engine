package com.workflow.engine.async;

import com.workflow.engine.engine.WorkflowExecutor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Thin async wrapper around WorkflowExecutor so that HTTP requests return
 * immediately (202 Accepted) and execution happens on the workflowExecutorPool.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AsyncWorkflowLauncher {

    private final WorkflowExecutor workflowExecutor;

    @Async("workflowExecutorPool")
    public void launchAsync(UUID executionId) {
        log.info("[ASYNC] Launching execution id={} on thread={}", executionId,
                Thread.currentThread().getName());
        try {
            workflowExecutor.execute(executionId);
        } catch (Exception e) {
            log.error("[ASYNC] Unhandled exception for execution id={}: {}", executionId, e.getMessage(), e);
        }
    }
}
