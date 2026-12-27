package com.reservas.api.core.company.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.common.exception.InvalidFieldException;
import com.reservas.api.common.tenant.CurrentTenant;
import com.reservas.api.core.company.domain.CompanyPaymentMethod;
import com.reservas.api.core.company.domain.PaymentDetails;
import com.reservas.api.core.company.domain.PaymentMethod;
import com.reservas.api.core.company.domain.PaymentMethods;
import com.reservas.api.core.company.repository.CompanyPaymentMethodRepository;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.core.user.domain.User;
import com.reservas.api.core.user.repository.UserRepository;
import com.reservas.api.core.user.service.CurrentPassword;

/** The company chooses how its customers can pay. Only new bookings follow the change. */
@Service
public class PaymentMethodSettings {

    private static final Logger log = LoggerFactory.getLogger(PaymentMethodSettings.class);

    private final CompanyPaymentMethods paymentMethods;
    private final CompanyPaymentMethodRepository methods;
    private final CompanyRepository companies;
    private final UserRepository users;
    private final CurrentPassword passwords;
    private final CurrentTenant tenant;
    private final TransactionOperations transaction;
    private final Clock clock;

    public PaymentMethodSettings(CompanyPaymentMethods paymentMethods, CompanyPaymentMethodRepository methods,
                                 CompanyRepository companies, UserRepository users, CurrentPassword passwords,
                                 CurrentTenant tenant, TransactionOperations transaction, Clock clock) {
        this.paymentMethods = paymentMethods;
        this.methods = methods;
        this.companies = companies;
        this.users = users;
        this.passwords = passwords;
        this.tenant = tenant;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** Every method, offered or not. */
    @Transactional(readOnly = true)
    public List<MethodSettings> all() {
        PaymentMethods current = paymentMethods.current();
        return Arrays.stream(PaymentMethod.values()).map(method -> settingsOf(current, method)).toList();
    }

    /**
     * What customers read tells them where to send their money, so changing it takes the password of the admin: an open
     * session is not enough. Turning a method on or off does not. The password is checked outside the transaction, so
     * its failures stay on record.
     */
    public MethodSettings update(MethodChange change, @Nullable String currentPassword, Long adminId) {
        String account = change.details().account();
        if (account != null && !PaymentDetails.isAccount(account)) {
            throw new InvalidFieldException("account", "Revisá el número: no es un CBU o CVU válido.");
        }
        boolean proved = !change.details().equals(paymentMethods.current().detailsOf(change.method()));
        if (proved) {
            passwords.require(adminId, currentPassword);
        }
        return Objects.requireNonNull(transaction.execute(status -> save(change, proved, adminId)));
    }

    private MethodSettings save(MethodChange change, boolean proved, Long adminId) {
        // One change at a time, so two of them cannot turn off the last methods together.
        companies.findByIdForUpdate(tenant.companyId().orElseThrow()).orElseThrow();
        PaymentMethods current = paymentMethods.current();
        PaymentMethod method = change.method();
        if (!proved && !change.details().equals(current.detailsOf(method))) {
            throw new ConflictException("Los datos cambiaron mientras los editabas. Volvé a abrirlos.");
        }
        requireAllowed(change, current);
        Instant now = clock.instant();
        if (method != PaymentMethod.CASH) {
            keepCash(current, adminId, now);
        }
        write(current, method, change.enabled(), change.details(), adminId, now);
        log.info("Medio de pago {} de la empresa {} cambiado por el usuario {}: {}{}", method,
                tenant.companyId().orElseThrow(), adminId, change.enabled() ? "activo" : "inactivo",
                proved ? ", con datos nuevos" : "");
        return settingsOf(paymentMethods.current(), method);
    }

    /** The company is about to have another method. Call it inside a transaction, with the company taken. */
    public void keepCash(Long adminId) {
        keepCash(paymentMethods.current(), adminId, clock.instant());
    }

    /** Cash that was offered only for lack of another one stays until the company turns it off. */
    private void keepCash(PaymentMethods current, Long adminId, Instant now) {
        if (current.offers(PaymentMethod.CASH)
                && current.find(PaymentMethod.CASH).filter(CompanyPaymentMethod::isEnabled).isEmpty()) {
            write(current, PaymentMethod.CASH, true, current.detailsOf(PaymentMethod.CASH), adminId, now);
        }
    }

    private static void requireAllowed(MethodChange change, PaymentMethods current) {
        PaymentMethod method = change.method();
        if (!change.enabled()) {
            if (current.isLast(method)) {
                throw new BusinessRuleException("Tiene que quedar al menos un medio de pago activo.");
            }
            return;
        }
        if (!current.isAvailable(method)) {
            throw new BusinessRuleException("Para ofrecer el pago online, primero conectá tu cuenta de Mercado Pago.");
        }
        if (method == PaymentMethod.TRANSFER && !change.details().allowTransfers()) {
            throw change.details().holder() == null
                    ? new InvalidFieldException("holder", "Indicá el titular de la cuenta.")
                    : new InvalidFieldException("alias", "Indicá el alias, o el CBU o CVU.");
        }
    }

    private void write(PaymentMethods current, PaymentMethod method, boolean enabled, PaymentDetails details,
                       Long adminId, Instant now) {
        CompanyPaymentMethod row = current.find(method).orElseGet(() -> new CompanyPaymentMethod(method));
        row.change(enabled, details, adminId, now);
        methods.saveAndFlush(row);
    }

    private MethodSettings settingsOf(PaymentMethods current, PaymentMethod method) {
        CompanyPaymentMethod row = current.find(method).orElse(null);
        return new MethodSettings(method, current.offers(method), current.isAvailable(method),
                current.detailsOf(method), row == null ? null : row.getUpdatedAt(),
                row == null ? null : users.findById(row.getUpdatedBy()).map(User::getName).orElse(null));
    }

    /** A method as it should be. The details that do not belong to it are ignored. */
    public record MethodChange(PaymentMethod method, boolean enabled, PaymentDetails details) {

        public MethodChange {
            details = switch (method) {
                case ONLINE -> PaymentDetails.NONE;
                case CASH -> details.onlyInstructions();
                case TRANSFER -> details;
            };
        }
    }

    /**
     * @param available whether the company may turn it on
     * @param updatedAt last change; null if it was never touched
     * @param updatedBy name of who made it
     */
    public record MethodSettings(PaymentMethod method, boolean enabled, boolean available, PaymentDetails details,
                                 @Nullable Instant updatedAt, @Nullable String updatedBy) {
    }
}
