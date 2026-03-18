package com.workflow.engine.service;

import com.workflow.engine.dto.RuleDto;
import com.workflow.engine.entity.Rule;
import com.workflow.engine.entity.Step;
import com.workflow.engine.repository.RuleRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RuleService {

    private final RuleRepository ruleRepository;
    private final StepService stepService;

    @Transactional
    public RuleDto.Response createRule(RuleDto.Request request) {
        log.info("Creating rule for stepId={}", request.getStepId());

        Step step = stepService.findById(request.getStepId());

        Rule rule = Rule.builder()
                .step(step)
                .condition(request.getCondition())
                .nextStepId(request.getNextStepId())
                .priority(request.getPriority() != null ? request.getPriority() : 0)
                .build();

        Rule saved = ruleRepository.save(rule);
        log.info("Rule created with id={}", saved.getId());
        return toResponse(saved);
    }

    public RuleDto.Response getRuleById(UUID id) {
        return toResponse(findById(id));
    }

    public List<RuleDto.Response> getRulesByStepId(UUID stepId) {
        return ruleRepository.findByStepIdOrderByPriorityAsc(stepId).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    public List<RuleDto.Response> getAllRules() {
        return ruleRepository.findAll().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public RuleDto.Response updateRule(UUID id, RuleDto.Request request) {
        log.info("Updating rule id={}", id);
        Rule rule = findById(id);

        if (!rule.getStep().getId().equals(request.getStepId())) {
            Step step = stepService.findById(request.getStepId());
            rule.setStep(step);
        }

        rule.setCondition(request.getCondition());
        rule.setNextStepId(request.getNextStepId());
        rule.setPriority(request.getPriority() != null ? request.getPriority() : rule.getPriority());

        Rule updated = ruleRepository.save(rule);
        log.info("Rule updated id={}", updated.getId());
        return toResponse(updated);
    }

    @Transactional
    public void deleteRule(UUID id) {
        log.info("Deleting rule id={}", id);
        Rule rule = findById(id);
        ruleRepository.delete(rule);
    }

    @Transactional
    public void deleteAllByStepId(UUID stepId) {
        ruleRepository.deleteAllByStepId(stepId);
    }

    public Rule findById(UUID id) {
        return ruleRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Rule not found with id: " + id));
    }

    public List<Rule> findRulesByStepIdPrioritized(UUID stepId) {
        return ruleRepository.findRulesByStepIdPrioritized(stepId);
    }

    public RuleDto.Response toResponse(Rule rule) {
        return RuleDto.Response.builder()
                .id(rule.getId())
                .stepId(rule.getStep().getId())
                .condition(rule.getCondition())
                .nextStepId(rule.getNextStepId())
                .priority(rule.getPriority())
                .createdAt(rule.getCreatedAt())
                .updatedAt(rule.getUpdatedAt())
                .build();
    }
}
