package com.workflow.engine.repository;

import com.workflow.engine.entity.Workflow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface WorkflowRepository extends JpaRepository<Workflow, UUID> {

    List<Workflow> findByIsActiveTrue();

    List<Workflow> findByName(String name);

    Optional<Workflow> findByNameAndVersion(String name, Integer version);

    @Query("SELECT w FROM Workflow w WHERE w.name = :name ORDER BY w.version DESC")
    List<Workflow> findAllVersionsByName(@Param("name") String name);

    @Query("SELECT w FROM Workflow w WHERE w.name = :name AND w.isActive = true ORDER BY w.version DESC")
    Optional<Workflow> findLatestActiveByName(@Param("name") String name);

    boolean existsByNameAndVersion(String name, Integer version);
}
