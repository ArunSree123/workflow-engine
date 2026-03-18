package com.workflow.engine.async;

import com.workflow.engine.entity.Execution;
import com.workflow.engine.enums.ExecutionStatus;
import com.workflow.engine.repository.ExecutionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Periodically picks up executions in RETRYING state and re-queues them
 * on the async executor pool.
 *
 * Runs every 30 seconds by default (configurable via application.properties:
 *   workflow.retry.interval-ms=30000 )
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RetryScheduler {

    private static final int MAX_RETRIES = 3;

    private final ExecutionRepository executionRepository;
    private final AsyncWorkflowLauncher asyncWorkflowLauncher;

    @Scheduled(fixedDelayString = "${workflow.retry.interval-ms:30000}",
               initialDelayString = "${workflow.retry.initial-delay-ms:10000}")
    public void retryFailedExecutions() {
        List<Execution> retryable = executionRepository.findRetryableExecutions(MAX_RETRIES);

        if (retryable.isEmpty()) return;

        log.info("[RETRY-SCHEDULER] Found {} execution(s) eligible for retry", retryable.size());

        for (Execution execution : retryable) {
            if (execution.getStatus() == ExecutionStatus.RETRYING) {
                log.info("[RETRY-SCHEDULER] Re-launching execution id={} (attempt {})",
                        execution.getId(), execution.getRetries());
                asyncWorkflowLauncher.launchAsync(execution.getId());
            }
        }
    }
}
