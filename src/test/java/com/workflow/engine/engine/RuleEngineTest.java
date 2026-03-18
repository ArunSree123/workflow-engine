package com.workflow.engine.engine;

import com.workflow.engine.entity.Rule;
import com.workflow.engine.entity.Step;
import com.workflow.engine.enums.StepType;
import com.workflow.engine.repository.StepRepository;
import com.workflow.engine.service.RuleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("RuleEngine Unit Tests")
class RuleEngineTest {

    @Mock private RuleService ruleService;
    @Mock private StepRepository stepRepository;

    @InjectMocks
    private RuleEngine ruleEngine;

    private Step currentStep;
    private Step nextStep;

    @BeforeEach
    void setUp() {
        currentStep = Step.builder()
                .id(UUID.randomUUID())
                .name("Decision Step")
                .stepType(StepType.DECISION)
                .stepOrder(1)
                .build();

        nextStep = Step.builder()
                .id(UUID.randomUUID())
                .name("Next Step")
                .stepType(StepType.TASK)
                .stepOrder(2)
                .build();
    }

    // ── evaluateRules ─────────────────────────────────────────────────────────

    @Test
    @DisplayName("evaluateRules: matching rule returns correct next step")
    void evaluateRules_matchingRule_returnsNextStep() {
        Rule rule = Rule.builder()
                .id(UUID.randomUUID())
                .step(currentStep)
                .condition("DEFAULT")
                .nextStepId(nextStep.getId())
                .priority(0)
                .build();

        when(ruleService.findRulesByStepIdPrioritized(currentStep.getId()))
                .thenReturn(List.of(rule));
        when(stepRepository.findById(nextStep.getId()))
                .thenReturn(Optional.of(nextStep));

        Optional<Step> result = ruleEngine.evaluateRules(currentStep, Map.of());

        assertThat(result).isPresent();
        assertThat(result.get().getId()).isEqualTo(nextStep.getId());
    }

    @Test
    @DisplayName("evaluateRules: no rules returns empty")
    void evaluateRules_noRules_returnsEmpty() {
        when(ruleService.findRulesByStepIdPrioritized(currentStep.getId()))
                .thenReturn(List.of());

        Optional<Step> result = ruleEngine.evaluateRules(currentStep, Map.of());

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("evaluateRules: no rule matches returns empty")
    void evaluateRules_noMatch_returnsEmpty() {
        Rule rule = Rule.builder()
                .id(UUID.randomUUID())
                .step(currentStep)
                .condition("data.status == 'APPROVED'")
                .nextStepId(nextStep.getId())
                .priority(0)
                .build();

        when(ruleService.findRulesByStepIdPrioritized(currentStep.getId()))
                .thenReturn(List.of(rule));

        Optional<Step> result = ruleEngine.evaluateRules(currentStep,
                Map.of("status", "REJECTED"));

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("evaluateRules: first matching rule wins by priority order")
    void evaluateRules_priorityOrder_firstMatchWins() {
        Step highPriorityNext = Step.builder().id(UUID.randomUUID()).name("High Priority").build();
        Step lowPriorityNext  = Step.builder().id(UUID.randomUUID()).name("Low Priority").build();

        Rule highRule = Rule.builder()
                .id(UUID.randomUUID()).step(currentStep)
                .condition("data.amount > 500").nextStepId(highPriorityNext.getId()).priority(1)
                .build();
        Rule lowRule = Rule.builder()
                .id(UUID.randomUUID()).step(currentStep)
                .condition("DEFAULT").nextStepId(lowPriorityNext.getId()).priority(99)
                .build();

        when(ruleService.findRulesByStepIdPrioritized(currentStep.getId()))
                .thenReturn(List.of(highRule, lowRule)); // already priority-sorted
        when(stepRepository.findById(highPriorityNext.getId()))
                .thenReturn(Optional.of(highPriorityNext));

        Optional<Step> result = ruleEngine.evaluateRules(currentStep,
                Map.of("amount", 1000));

        assertThat(result).isPresent();
        assertThat(result.get().getId()).isEqualTo(highPriorityNext.getId());
    }

    @Test
    @DisplayName("evaluateRules: null nextStepId on matching rule returns empty (terminal)")
    void evaluateRules_nullNextStepId_returnsEmpty() {
        Rule terminalRule = Rule.builder()
                .id(UUID.randomUUID()).step(currentStep)
                .condition("DEFAULT").nextStepId(null).priority(0)
                .build();

        when(ruleService.findRulesByStepIdPrioritized(currentStep.getId()))
                .thenReturn(List.of(terminalRule));

        Optional<Step> result = ruleEngine.evaluateRules(currentStep, Map.of());

        assertThat(result).isEmpty();
    }

    // ── evaluateCondition: DEFAULT / booleans ─────────────────────────────────

    @Nested
    @DisplayName("Condition: DEFAULT and boolean literals")
    class DefaultAndBooleanConditions {

        @Test
        void DEFAULT_alwaysTrue() {
            assertThat(ruleEngine.evaluateCondition("DEFAULT", Map.of())).isTrue();
        }

        @Test
        void true_literal_alwaysTrue() {
            assertThat(ruleEngine.evaluateCondition("true", Map.of())).isTrue();
        }

        @Test
        void blank_condition_returnsFalse() {
            assertThat(ruleEngine.evaluateCondition("  ", Map.of())).isFalse();
        }

        @Test
        void null_condition_returnsFalse() {
            assertThat(ruleEngine.evaluateCondition(null, Map.of())).isFalse();
        }
    }

    // ── evaluateCondition: equality ───────────────────────────────────────────

    @Nested
    @DisplayName("Condition: String equality (==)")
    class StringEqualityConditions {

        @Test
        void stringEquals_match() {
            assertThat(ruleEngine.evaluateCondition(
                    "data.status == 'APPROVED'",
                    Map.of("status", "APPROVED"))).isTrue();
        }

        @Test
        void stringEquals_noMatch() {
            assertThat(ruleEngine.evaluateCondition(
                    "data.status == 'APPROVED'",
                    Map.of("status", "REJECTED"))).isFalse();
        }

        @Test
        void stringNotEquals_match() {
            assertThat(ruleEngine.evaluateCondition(
                    "data.status != 'REJECTED'",
                    Map.of("status", "APPROVED"))).isTrue();
        }

        @Test
        void stringNotEquals_noMatch() {
            assertThat(ruleEngine.evaluateCondition(
                    "data.status != 'APPROVED'",
                    Map.of("status", "APPROVED"))).isFalse();
        }

        @Test
        void booleanEquals_true() {
            assertThat(ruleEngine.evaluateCondition(
                    "data.approved == true",
                    Map.of("approved", true))).isTrue();
        }

        @Test
        void booleanEquals_false() {
            assertThat(ruleEngine.evaluateCondition(
                    "data.approved == false",
                    Map.of("approved", true))).isFalse();
        }

        @Test
        void nullCheck_notNull() {
            assertThat(ruleEngine.evaluateCondition(
                    "data.orderId != null",
                    Map.of("orderId", "ORD-001"))).isTrue();
        }

        @Test
        void missingKey_equalsNull_isTrue() {
            assertThat(ruleEngine.evaluateCondition(
                    "data.missing == null",
                    Map.of())).isTrue();
        }
    }

    // ── evaluateCondition: numeric comparisons ────────────────────────────────

    @Nested
    @DisplayName("Condition: Numeric comparisons")
    class NumericConditions {

        @ParameterizedTest(name = "amount={1}, condition=''{0}'' → {2}")
        @CsvSource({
            "data.amount > 1000,  1500, true",
            "data.amount > 1000,  1000, false",
            "data.amount >= 1000, 1000, true",
            "data.amount >= 1000,  999, false",
            "data.amount < 500,    400, true",
            "data.amount < 500,    500, false",
            "data.amount <= 500,   500, true",
            "data.amount <= 500,   501, false",
        })
        void numericComparison(String condition, double amount, boolean expected) {
            boolean result = ruleEngine.evaluateCondition(condition, Map.of("amount", amount));
            assertThat(result).isEqualTo(expected);
        }

        @Test
        void integerAmount_greaterThan() {
            assertThat(ruleEngine.evaluateCondition(
                    "data.amount > 100",
                    Map.of("amount", 200))).isTrue();
        }
    }

    // ── evaluateCondition: malformed / edge cases ─────────────────────────────

    @Nested
    @DisplayName("Condition: Edge cases and malformed input")
    class EdgeCaseConditions {

        @Test
        void malformedCondition_returnsFalse() {
            assertThat(ruleEngine.evaluateCondition(
                    "this is not valid", Map.of())).isFalse();
        }

        @Test
        void missingDataKey_numericComparison_returnsFalse() {
            assertThat(ruleEngine.evaluateCondition(
                    "data.missing > 100", Map.of())).isFalse();
        }

        @Test
        void nullDataMap_stringEquals_returnsFalse() {
            assertThat(ruleEngine.evaluateCondition(
                    "data.status == 'APPROVED'", null)).isFalse();
        }

        @Test
        void nestedDataKey_resolved() {
            Map<String, Object> nested = Map.of("order", Map.of("status", "PAID"));
            assertThat(ruleEngine.evaluateCondition(
                    "data.order.status == 'PAID'", nested)).isTrue();
        }
    }
}
