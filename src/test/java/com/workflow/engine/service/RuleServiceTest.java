package com.workflow.engine.service;

import com.workflow.engine.dto.RuleDto;
import com.workflow.engine.entity.Rule;
import com.workflow.engine.entity.Step;
import com.workflow.engine.entity.Workflow;
import com.workflow.engine.enums.StepType;
import com.workflow.engine.repository.RuleRepository;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RuleService Unit Tests")
class RuleServiceTest {

    @Mock private RuleRepository ruleRepository;
    @Mock private StepService stepService;

    @InjectMocks
    private RuleService ruleService;

    private Step step;
    private Rule rule;
    private RuleDto.Request request;

    @BeforeEach
    void setUp() {
        Workflow workflow = Workflow.builder()
                .id(UUID.randomUUID()).name("WF").version(1).isActive(true).build();

        step = Step.builder()
                .id(UUID.randomUUID()).workflow(workflow)
                .name("Decision").stepType(StepType.DECISION).stepOrder(1)
                .build();

        UUID nextStepId = UUID.randomUUID();

        rule = Rule.builder()
                .id(UUID.randomUUID())
                .step(step)
                .condition("data.amount > 100")
                .nextStepId(nextStepId)
                .priority(1)
                .build();

        request = RuleDto.Request.builder()
                .stepId(step.getId())
                .condition("data.amount > 100")
                .nextStepId(nextStepId)
                .priority(1)
                .build();
    }

    @Test
    @DisplayName("createRule: valid request saves and returns response")
    void createRule_success() {
        when(stepService.findById(step.getId())).thenReturn(step);
        when(ruleRepository.save(any(Rule.class))).thenReturn(rule);

        RuleDto.Response response = ruleService.createRule(request);

        assertThat(response).isNotNull();
        assertThat(response.getCondition()).isEqualTo("data.amount > 100");
        assertThat(response.getPriority()).isEqualTo(1);
        verify(ruleRepository).save(any(Rule.class));
    }

    @Test
    @DisplayName("createRule: null priority defaults to 0")
    void createRule_nullPriority_defaultsToZero() {
        request.setPriority(null);
        when(stepService.findById(step.getId())).thenReturn(step);

        Rule defaultRule = Rule.builder()
                .id(UUID.randomUUID()).step(step)
                .condition("DEFAULT").priority(0).build();
        when(ruleRepository.save(any())).thenReturn(defaultRule);

        RuleDto.Response response = ruleService.createRule(request);

        assertThat(response.getPriority()).isEqualTo(0);
    }

    @Test
    @DisplayName("getRuleById: found returns response")
    void getRuleById_found() {
        when(ruleRepository.findById(rule.getId())).thenReturn(Optional.of(rule));

        RuleDto.Response response = ruleService.getRuleById(rule.getId());

        assertThat(response.getId()).isEqualTo(rule.getId());
    }

    @Test
    @DisplayName("getRuleById: not found throws EntityNotFoundException")
    void getRuleById_notFound_throws() {
        UUID id = UUID.randomUUID();
        when(ruleRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ruleService.getRuleById(id))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    @DisplayName("getRulesByStepId: returns priority-sorted list")
    void getRulesByStepId_returnsList() {
        when(ruleRepository.findByStepIdOrderByPriorityAsc(step.getId()))
                .thenReturn(List.of(rule));

        List<RuleDto.Response> results = ruleService.getRulesByStepId(step.getId());

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getStepId()).isEqualTo(step.getId());
    }

    @Test
    @DisplayName("updateRule: updates condition, priority, and nextStepId")
    void updateRule_updatesFields() {
        UUID newNextStepId = UUID.randomUUID();
        RuleDto.Request updateReq = RuleDto.Request.builder()
                .stepId(step.getId())
                .condition("DEFAULT")
                .nextStepId(newNextStepId)
                .priority(99)
                .build();

        Rule updated = Rule.builder()
                .id(rule.getId()).step(step)
                .condition("DEFAULT").nextStepId(newNextStepId).priority(99)
                .build();

        when(ruleRepository.findById(rule.getId())).thenReturn(Optional.of(rule));
        when(ruleRepository.save(any())).thenReturn(updated);

        RuleDto.Response response = ruleService.updateRule(rule.getId(), updateReq);

        assertThat(response.getCondition()).isEqualTo("DEFAULT");
        assertThat(response.getPriority()).isEqualTo(99);
        assertThat(response.getNextStepId()).isEqualTo(newNextStepId);
    }

    @Test
    @DisplayName("deleteRule: calls repository delete")
    void deleteRule_callsDelete() {
        when(ruleRepository.findById(rule.getId())).thenReturn(Optional.of(rule));

        ruleService.deleteRule(rule.getId());

        verify(ruleRepository).delete(rule);
    }

    @Test
    @DisplayName("deleteAllByStepId: delegates to repository")
    void deleteAllByStepId_delegates() {
        ruleService.deleteAllByStepId(step.getId());

        verify(ruleRepository).deleteAllByStepId(step.getId());
    }

    @Test
    @DisplayName("findRulesByStepIdPrioritized: delegates to repository query")
    void findRulesByStepIdPrioritized_delegates() {
        when(ruleRepository.findRulesByStepIdPrioritized(step.getId()))
                .thenReturn(List.of(rule));

        List<Rule> results = ruleService.findRulesByStepIdPrioritized(step.getId());

        assertThat(results).hasSize(1);
        verify(ruleRepository).findRulesByStepIdPrioritized(step.getId());
    }
}
