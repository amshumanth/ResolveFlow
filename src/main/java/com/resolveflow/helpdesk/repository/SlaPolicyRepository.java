package com.resolveflow.helpdesk.repository;

import com.resolveflow.helpdesk.entity.Priority;
import com.resolveflow.helpdesk.entity.SlaPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SlaPolicyRepository extends JpaRepository<SlaPolicy, Long> {

    Optional<SlaPolicy> findByPriority(Priority priority);

    List<SlaPolicy> findAllByOrderByIdAsc();
}
