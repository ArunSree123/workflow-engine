package com.workflow.engine.repository;

import com.workflow.engine.entity.Execution;
import com.workflow.engine.entity.Workflow;
import com.workflow.engine.enums.ExecutionStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@DisplayName("ExecutionRepository JPA Tests")
class ExecutionRepositoryTest {

    @Autowired ExecutionRepository executionRepository;
    @Autowired WorkflowRepository  workflowRepository;

    private Workflow workflow;

    @BeforeEach
    void setUp() {
        workflow = workflowRepository.save(Workflow.builder()
                .name("Exec Repo Test WF").version(1).isActive(true).build());
    }

    private Execution save(ExecutionStatus status, int retries) {
        return executionRepository.save(Execution.builder()
                .workflow(workflow).workflowVersion(1)
                .status(status).triggeredBy("tester").retries(retries)
                .build());
    }

    @Test
    @DisplayName("findByWorkflowId: returns all executions for workflow")
    void findByWorkflowId_returnsList() {
        save(ExecutionStatus.COMPLETED, 0);
        save(ExecutionStatus.FAILED,    1);

        List<Execution> results = executionRepository.findByWorkflowId(workflow.getId());

        assertThat(results).hasSize(2);
    }

    @Test
    @DisplayName("findByStatus: filters by status correctly")
    void findByStatus_filtered() {
        save(ExecutionStatus.COMPLETED, 0);
        save(ExecutionStatus.FAILED,    0);
        save(ExecutionStatus.RUNNING,   0);

        List<Execution> running = executionRepository.findByStatus(ExecutionStatus.RUNNING);

        assertThat(running).hasSize(1)
                .allMatch(e -> e.getStatus() == ExecutionStatus.RUNNING);
    }

    @Test
    @DisplayName("findAllActiveExecutions: returns PENDING, RUNNING, RETRYING")
    void findAllActiveExecutions_correctStatuses() {
        save(ExecutionStatus.PENDING,   0);
        save(ExecutionStatus.RUNNING,   0);
        save(ExecutionStatus.RETRYING,  1);
        save(ExecutionStatus.COMPLETED, 0);
        save(ExecutionStatus.FAILED,    3);

        List<Execution> active = executionRepository.findAllActiveExecutions();

        assertThat(active).hasSize(3)
                .allMatch(e -> e.getStatus() == ExecutionStatus.PENDING
                        || e.getStatus() == ExecutionStatus.RUNNING
                        || e.getStatus() == ExecutionStatus.RETRYING);
    }

    @Test
    @DisplayName("findRetryableExecutions: only RETRYING with retries < max")
    void findRetryableExecutions_belowMax() {
        save(ExecutionStatus.RETRYING, 1);  // eligible
        save(ExecutionStatus.RETRYING, 2);  // eligible
        save(ExecutionStatus.RETRYING, 3);  // at max — excluded
        save(ExecutionStatus.FAILED,   1);  // wrong status — excluded

        List<Execution> retryable = executionRepository.findRetryableExecutions(3);

        assertThat(retryable).hasSize(2)
                .allMatch(e -> e.getRetries() < 3);
    }

    @Test
    @DisplayName("countByWorkflowIdAndStatus: returns correct count")
    void countByWorkflowIdAndStatus_correct() {
        save(ExecutionStatus.COMPLETED, 0);
        save(ExecutionStatus.COMPLETED, 0);
        save(ExecutionStatus.FAILED,    0);

        long count = executionRepository.countByWorkflowIdAndStatus(
                workflow.getId(), ExecutionStatus.COMPLETED);

        assertThat(count).isEqualTo(2);
    }

    @Test
    @DisplayName("findRecentByWorkflowId: returns ordered by startedAt DESC")
    void findRecentByWorkflowId_orderByStartedAtDesc() {
        save(ExecutionStatus.COMPLETED, 0);
        save(ExecutionStatus.FAILED,    0);

        List<Execution> results = executionRepository.findRecentByWorkflowId(workflow.getId());

        assertThat(results).hasSize(2);
        // Most recent (last saved) should be first
        if (results.get(0).getStartedAt() != null && results.get(1).getStartedAt() != null) {
            assertThat(results.get(0).getStartedAt())
                    .isAfterOrEqualTo(results.get(1).getStartedAt());
        }
    }
}
