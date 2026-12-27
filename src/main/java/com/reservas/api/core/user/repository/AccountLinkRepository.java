package com.reservas.api.core.user.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.reservas.api.core.user.domain.AccountLink;

import jakarta.persistence.LockModeType;

public interface AccountLinkRepository extends JpaRepository<AccountLink, Long> {

    Optional<AccountLink> findByUserId(Long userId);

    Optional<AccountLink> findByKeyHash(String keyHash);

    /** Two uses at once: the second one waits and finds it used. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from AccountLink l where l.keyHash = :keyHash")
    Optional<AccountLink> findByKeyHashForUpdate(@Param("keyHash") String keyHash);
}
