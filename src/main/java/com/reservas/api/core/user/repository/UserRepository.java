package com.reservas.api.core.user.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.reservas.api.core.user.domain.Role;
import com.reservas.api.core.user.domain.User;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByPhone(String phone);

    boolean existsByRole(Role role);

    List<User> findAllByOrderByActiveDescNameAsc();

    /** Someone who can get into the panel with that role. */
    boolean existsByRoleAndActiveTrueAndPasswordSetTrue(Role role);

    @Query("""
            select new com.reservas.api.core.user.repository.ActiveAccount(u.name, u.role, c.slug)
            from User u join Company c on c.id = u.companyId
            where u.id = :id and u.active = true and c.active = true""")
    Optional<ActiveAccount> findActiveAccount(@Param("id") Long id);
}
