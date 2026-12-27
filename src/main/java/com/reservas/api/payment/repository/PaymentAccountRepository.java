package com.reservas.api.payment.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.reservas.api.payment.domain.PaymentAccount;

import jakarta.persistence.LockModeType;

public interface PaymentAccountRepository extends JpaRepository<PaymentAccount, Long> {

    /** The one of the current company: there is one per company. */
    Optional<PaymentAccount> findFirstBy();

    /** For changes that must go one at a time, and for a checkout that needs it to stay connected. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from PaymentAccount a")
    Optional<PaymentAccount> findForUpdate();
}
