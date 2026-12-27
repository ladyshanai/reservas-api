package com.reservas.api.core.company.domain;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The ways to pay of one company, the ones it set and the ones it never touched. A company always offers one:
 * it starts with the online payment, and with cash if it has nothing else.
 */
public final class PaymentMethods {

    private final boolean onlineAllowed;
    private final Map<PaymentMethod, CompanyPaymentMethod> set;

    /** @param onlineAllowed whether this company can collect online: the platform lets it, and it has where */
    public PaymentMethods(boolean onlineAllowed, Collection<CompanyPaymentMethod> set) {
        this.onlineAllowed = onlineAllowed;
        this.set = set.stream().collect(Collectors.toMap(CompanyPaymentMethod::getMethod, Function.identity()));
    }

    /** What customers can choose. Never empty. */
    public Set<PaymentMethod> offered() {
        Set<PaymentMethod> offered = enabled();
        return offered.isEmpty() ? EnumSet.of(PaymentMethod.CASH) : offered;
    }

    public boolean offers(PaymentMethod method) {
        return offered().contains(method);
    }

    /** Whether turning this one off would leave customers without a way to pay. */
    public boolean isLast(PaymentMethod method) {
        return offered().equals(EnumSet.of(method));
    }

    /** Whether the company may turn it on. */
    public boolean isAvailable(PaymentMethod method) {
        return method != PaymentMethod.ONLINE || onlineAllowed;
    }

    public Optional<CompanyPaymentMethod> find(PaymentMethod method) {
        return Optional.ofNullable(set.get(method));
    }

    public PaymentDetails detailsOf(PaymentMethod method) {
        return find(method).map(CompanyPaymentMethod::details).orElse(PaymentDetails.NONE);
    }

    private Set<PaymentMethod> enabled() {
        Set<PaymentMethod> enabled = EnumSet.noneOf(PaymentMethod.class);
        for (PaymentMethod method : PaymentMethod.values()) {
            if (isAvailable(method)
                    && find(method).map(CompanyPaymentMethod::isEnabled).orElse(method == PaymentMethod.ONLINE)) {
                enabled.add(method);
            }
        }
        return enabled;
    }
}
