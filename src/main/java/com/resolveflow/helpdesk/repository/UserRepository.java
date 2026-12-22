package com.resolveflow.helpdesk.repository;

import com.resolveflow.helpdesk.entity.Role;
import com.resolveflow.helpdesk.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<User> findByRoleAndActiveTrueOrderByIdAsc(Role role);

    List<User> findAllByOrderByIdAsc();
}
