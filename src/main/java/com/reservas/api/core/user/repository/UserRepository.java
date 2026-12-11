package com.reservas.api.core.user.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.core.user.domain.Role;
import com.reservas.api.core.user.domain.User;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByPhone(String phone);

    boolean existsByRole(Role role);
}
