package com.workflow.engine.engine;

import com.workflow.engine.entity.Rule;
import com.workflow.engine.entity.Step;
import com.workflow.engine.repository.StepRepository;
import com.workflow.engine.service.RuleService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * RuleEngine evaluates transition rules for a given step.
 *
 * Condition syntax (simple expression language):
 *   "data.status == 'APPROVED'"
 *   "data.amount > 1000"
 *   "data.retries < 3"
 *   "DEFAULT"   →  always matches (fallback rule)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RuleEngine {

    private final RuleService ruleService;
    private final StepRepository stepRepository;

    /**
     * Evaluate all rules for the given step against the current execution data
     * and return the next Step to transition to, if any.
     *
     * @param currentStep   the step whose outgoing rules should be evaluated
     * @param executionData parsed JSON data map from the current execution
     * @return Optional containing the next Step, or empty if no rule matched
     */
    public Optional<Step> evaluateRules(Step currentStep, Map<String, Object> executionData) {
        List<Rule> rules = ruleService.findRulesByStepIdPrioritized(currentStep.getId());

        if (rules.isEmpty()) {
            log.debug("No rules found for step id={}", currentStep.getId());
            return Optional.empty();
        }

        log.debug("Evaluating {} rules for step id={}", rules.size(), currentStep.getId());

        for (Rule rule : rules) {
            boolean matched = evaluateCondition(rule.getCondition(), executionData);
            log.debug("Rule id={} condition='{}' matched={}", rule.getId(), rule.getCondition(), matched);

            if (matched) {
                if (rule.getNextStepId() == null) {
                    log.info("Rule matched but nextStepId is null — treating as terminal for step id={}", currentStep.getId());
                    return Optional.empty();
                }
                Step nextStep = stepRepository.findById(rule.getNextStepId())
                        .orElseThrow(() -> new EntityNotFoundException(
                                "Next step not found with id: " + rule.getNextStepId()));
                log.info("Rule id={} matched → transitioning to step id={}", rule.getId(), nextStep.getId());
                return Optional.of(nextStep);
            }
        }

        log.warn("No rule matched for step id={}", currentStep.getId());
        return Optional.empty();
    }

    /**
     * Evaluate a single condition string against the execution data map.
     *
     * Supported condition formats:
     *   "DEFAULT"                    → always true
     *   "data.<key> == '<value>'"    → string equality check
     *   "data.<key> != '<value>'"    → string inequality check
     *   "data.<key> > <number>"      → numeric greater-than
     *   "data.<key> >= <number>"     → numeric greater-than-or-equal
     *   "data.<key> < <number>"      → numeric less-than
     *   "data.<key> <= <number>"     → numeric less-than-or-equal
     *   "data.<key> == true/false"   → boolean check
     *   "data.<key> != null"         → existence check
     */
    public boolean evaluateCondition(String condition, Map<String, Object> data) {
        if (condition == null || condition.isBlank()) {
            return false;
        }

        String trimmed = condition.trim();

        // Always-true fallback
        if ("DEFAULT".equalsIgnoreCase(trimmed) || "true".equalsIgnoreCase(trimmed)) {
            return true;
        }

        try {
            // --- Equality: data.key == 'value'
            if (trimmed.contains("==")) {
                String[] parts = trimmed.split("==", 2);
                String key = extractKey(parts[0].trim());
                String expected = parts[1].trim().replaceAll("^['\"]|['\"]$", "");
                Object actual = resolveValue(key, data);
                if (actual == null) return "null".equalsIgnoreCase(expected);
                if ("true".equalsIgnoreCase(expected) || "false".equalsIgnoreCase(expected)) {
                    return Boolean.parseBoolean(expected) == Boolean.parseBoolean(actual.toString());
                }
                return expected.equals(actual.toString());
            }

            // --- Inequality: data.key != 'value'
            if (trimmed.contains("!=")) {
                String[] parts = trimmed.split("!=", 2);
                String key = extractKey(parts[0].trim());
                String expected = parts[1].trim().replaceAll("^['\"]|['\"]$", "");
                Object actual = resolveValue(key, data);
                if ("null".equalsIgnoreCase(expected)) return actual != null;
                return actual != null && !expected.equals(actual.toString());
            }

            // --- Greater-than-or-equal: data.key >= number
            if (trimmed.contains(">=")) {
                String[] parts = trimmed.split(">=", 2);
                String key = extractKey(parts[0].trim());
                double threshold = Double.parseDouble(parts[1].trim());
                Object actual = resolveValue(key, data);
                return actual != null && toDouble(actual) >= threshold;
            }

            // --- Less-than-or-equal: data.key <= number
            if (trimmed.contains("<=")) {
                String[] parts = trimmed.split("<=", 2);
                String key = extractKey(parts[0].trim());
                double threshold = Double.parseDouble(parts[1].trim());
                Object actual = resolveValue(key, data);
                return actual != null && toDouble(actual) <= threshold;
            }

            // --- Greater-than: data.key > number
            if (trimmed.contains(">")) {
                String[] parts = trimmed.split(">", 2);
                String key = extractKey(parts[0].trim());
                double threshold = Double.parseDouble(parts[1].trim());
                Object actual = resolveValue(key, data);
                return actual != null && toDouble(actual) > threshold;
            }

            // --- Less-than: data.key < number
            if (trimmed.contains("<")) {
                String[] parts = trimmed.split("<", 2);
                String key = extractKey(parts[0].trim());
                double threshold = Double.parseDouble(parts[1].trim());
                Object actual = resolveValue(key, data);
                return actual != null && toDouble(actual) < threshold;
            }

        } catch (Exception e) {
            log.error("Error evaluating condition '{}': {}", condition, e.getMessage());
            return false;
        }

        log.warn("Unrecognized condition format: '{}'", condition);
        return false;
    }

    // Extract key name from "data.someKey" → "someKey"
    private String extractKey(String expression) {
        if (expression.startsWith("data.")) {
            return expression.substring(5);
        }
        return expression;
    }

    // Resolve a dot-separated key from the data map (supports one level of nesting)
    @SuppressWarnings("unchecked")
    private Object resolveValue(String key, Map<String, Object> data) {
        if (data == null) return null;
        if (key.contains(".")) {
            String[] parts = key.split("\\.", 2);
            Object nested = data.get(parts[0]);
            if (nested instanceof Map) {
                return resolveValue(parts[1], (Map<String, Object>) nested);
            }
            return null;
        }
        return data.get(key);
    }

    private double toDouble(Object value) {
        if (value instanceof Number) return ((Number) value).doubleValue();
        return Double.parseDouble(value.toString());
    }
}
