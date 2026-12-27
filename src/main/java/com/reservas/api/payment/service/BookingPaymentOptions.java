package com.reservas.api.payment.service;

import java.util.Optional;

import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.company.domain.PaymentDetails;
import com.reservas.api.core.company.domain.PaymentMethod;
import com.reservas.api.core.company.domain.PaymentMethods;
import com.reservas.api.core.company.service.CompanyPaymentMethods;

/**
 * How a booking still unpaid can be paid. The method its customer chose stays, even if the company no longer offers it.
 * One to be paid directly can also be paid online, but not the other way round: it would stretch its time to pay.
 */
@Component
public class BookingPaymentOptions {

    private final CompanyPaymentMethods paymentMethods;

    public BookingPaymentOptions(CompanyPaymentMethods paymentMethods) {
        this.paymentMethods = paymentMethods;
    }

    /** Whether its customer may start an online payment. */
    @Transactional(readOnly = true)
    public boolean isPayableOnline(Booking booking) {
        return isOpen(booking, PaymentMethod.ONLINE, paymentMethods.current());
    }

    /** Empty if it is not waiting for its payment. Only for who may manage the booking: it tells the account. */
    @Transactional(readOnly = true)
    public Optional<PaymentOptions> of(Booking booking) {
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            return Optional.empty();
        }
        PaymentMethods current = paymentMethods.current();
        return Optional.of(new PaymentOptions(isOpen(booking, PaymentMethod.ONLINE, current),
                detailsIfOpen(booking, PaymentMethod.TRANSFER, current),
                detailsIfOpen(booking, PaymentMethod.CASH, current)));
    }

    private static @Nullable PaymentDetails detailsIfOpen(Booking booking, PaymentMethod method,
                                                          PaymentMethods current) {
        return isOpen(booking, method, current) ? current.detailsOf(method) : null;
    }

    private static boolean isOpen(Booking booking, PaymentMethod method, PaymentMethods current) {
        if (!current.isAvailable(method)) {
            // Without an account there is nowhere to pay online, whatever the customer chose.
            return false;
        }
        PaymentMethod chosen = booking.getPaymentMethod();
        if (chosen == null) {
            // The company made it: any method it offers will do.
            return current.offers(method);
        }
        return chosen == method || method == PaymentMethod.ONLINE && current.offers(method);
    }

    /**
     * @param online   it can be paid at the provider
     * @param transfer where to transfer; null if it cannot be paid that way
     * @param cash     what to know to pay in cash; null if it cannot be paid that way
     */
    public record PaymentOptions(boolean online, @Nullable PaymentDetails transfer, @Nullable PaymentDetails cash) {
    }
}
