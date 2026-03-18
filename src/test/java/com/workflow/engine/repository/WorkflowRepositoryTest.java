package com.workflow.engine.repository;

import com.workflow.engine.entity.Workflow;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@DisplayName("WorkflowRepository JPA Tests")
class WorkflowRepositoryTest {

    @Autowired
    WorkflowRepository workflowRepository;

    private Workflow save(String name, int version, boolean active) {
        return workflowRepository.save(Workflow.builder()
                .name(name).version(version).isActive(active).build());
    }

    @Test
    @DisplayName("findByIsActiveTrue: returns only active workflows")
    void findByIsActiveTrue_returnsOnlyActive() {
        save("Active Workflow",   1, true);
        save("Inactive Workflow", 1, false);

        List<Workflow> results = workflowRepository.findByIsActiveTrue();

        assertThat(results).allMatch(Workflow::getIsActive);
        assertThat(results).extracting(Workflow::getName)
                .contains("Active Workflow")
                .doesNotContain("Inactive Workflow");
    }

    @Test
    @DisplayName("existsByNameAndVersion: true when matching record exists")
    void existsByNameAndVersion_true() {
        save("My Workflow", 1, true);
        assertThat(workflowRepository.existsByNameAndVersion("My Workflow", 1)).isTrue();
    }

    @Test
    @DisplayName("existsByNameAndVersion: false when no match")
    void existsByNameAndVersion_false() {
        assertThat(workflowRepository.existsByNameAndVersion("Ghost Workflow", 99)).isFalse();
    }

    @Test
    @DisplayName("findByNameAndVersion: returns correct workflow")
    void findByNameAndVersion_found() {
        save("Versioned Workflow", 2, true);

        Optional<Workflow> result = workflowRepository.findByNameAndVersion("Versioned Workflow", 2);

        assertThat(result).isPresent();
        assertThat(result.get().getVersion()).isEqualTo(2);
    }

    @Test
    @DisplayName("findAllVersionsByName: returns all versions ordered DESC")
    void findAllVersionsByName_multipleVersions() {
        save("Multi Version", 1, true);
        save("Multi Version", 2, true);
        save("Multi Version", 3, false);

        List<Workflow> results = workflowRepository.findAllVersionsByName("Multi Version");

        assertThat(results).hasSize(3);
        // Verify descending version order
        assertThat(results.get(0).getVersion()).isGreaterThan(results.get(1).getVersion());
    }

    @Test
    @DisplayName("findLatestActiveByName: returns highest active version")
    void findLatestActiveByName_returnsHighestActive() {
        save("Flagship Workflow", 1, false);
        save("Flagship Workflow", 2, true);
        save("Flagship Workflow", 3, true);

        Optional<Workflow> result = workflowRepository.findLatestActiveByName("Flagship Workflow");

        assertThat(result).isPresent();
        assertThat(result.get().getVersion()).isEqualTo(3);
    }

    @Test
    @DisplayName("findLatestActiveByName: empty when no active versions")
    void findLatestActiveByName_noneActive_empty() {
        save("Disabled Workflow", 1, false);

        Optional<Workflow> result = workflowRepository.findLatestActiveByName("Disabled Workflow");

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("createdAt is auto-populated on save")
    void createdAt_autoPopulated() {
        Workflow saved = save("Timestamped Workflow", 1, true);
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
    }
}
