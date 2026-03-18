package com.workflow.engine.init;

import com.workflow.engine.entity.Rule;
import com.workflow.engine.entity.Step;
import com.workflow.engine.entity.Workflow;
import com.workflow.engine.enums.StepType;
import com.workflow.engine.repository.RuleRepository;
import com.workflow.engine.repository.StepRepository;
import com.workflow.engine.repository.WorkflowRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Seeds a sample "Order Approval" workflow on startup.
 * Skipped if data already exists. Disabled in test profile.
 *
 * Graph: START → VALIDATE → DECISION → (amount > 1000 → MANAGER | DEFAULT → AUTO) → NOTIFY → END
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Profile("!test")
public class DataInitializer implements CommandLineRunner {

    private final WorkflowRepository workflowRepository;
    private final StepRepository     stepRepository;
    private final RuleRepository     ruleRepository;

    @Override
    @Transactional
    public void run(String... args) {
        if (workflowRepository.existsByNameAndVersion("Order Approval Workflow", 1)) {
            log.info("[SEED] Sample workflow already exists — skipping");
            return;
        }

        log.info("[SEED] Seeding sample workflow…");

        Workflow wf = workflowRepository.save(Workflow.builder()
                .name("Order Approval Workflow")
                .version(1)
                .isActive(true)
                .inputSchema("{\"orderId\":\"string\",\"amount\":\"number\",\"customerId\":\"string\"}")
                .build());

        Step start   = step(wf, "Start",           StepType.START,        1, null);
        Step validate = step(wf, "Validate Order",  StepType.TASK,         2, "{\"action\":\"validateOrder\"}");
        Step decide   = step(wf, "Amount Decision", StepType.DECISION,     3, null);
        Step manager  = step(wf, "Manager Review",  StepType.TASK,         4, "{\"action\":\"requestApproval\"}");
        Step autoApp  = step(wf, "Auto Approve",    StepType.TASK,         5, "{\"action\":\"autoApprove\"}");
        Step notify   = step(wf, "Notify Customer", StepType.NOTIFICATION, 6, "{\"template\":\"order-approved\"}");
        Step end      = step(wf, "End",             StepType.END,          7, null);

        wf.setStartStepId(start.getId());
        workflowRepository.save(wf);

        rule(start,   "DEFAULT",             validate.getId(), 0);
        rule(validate,"DEFAULT",             decide.getId(),   0);
        rule(decide,  "data.amount > 1000",  manager.getId(),  1);
        rule(decide,  "DEFAULT",             autoApp.getId(),  99);
        rule(manager, "DEFAULT",             notify.getId(),   0);
        rule(autoApp, "DEFAULT",             notify.getId(),   0);
        rule(notify,  "DEFAULT",             end.getId(),      0);

        log.info("[SEED] Sample workflow seeded — id={}", wf.getId());
    }

    private Step step(Workflow wf, String name, StepType type, int order, String metadata) {
        return stepRepository.save(Step.builder()
                .workflow(wf).name(name).stepType(type).stepOrder(order).metadata(metadata).build());
    }

    private void rule(Step from, String condition, UUID nextId, int priority) {
        ruleRepository.save(Rule.builder()
                .step(from).condition(condition).nextStepId(nextId).priority(priority).build());
    }
}
