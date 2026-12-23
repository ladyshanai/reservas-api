package com.reservas.api.payment.web;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.payment.service.PaymentService;
import com.reservas.api.payment.web.dto.PaymentConfirmationResponse;
import com.reservas.api.payment.web.dto.RecordPaymentRequest;
import com.reservas.api.payment.web.dto.RefundResponse;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
public class AdminPaymentController {

    private final PaymentService payments;

    public AdminPaymentController(PaymentService payments) {
        this.payments = payments;
    }

    /** "Registrar cobro": the customer paid in cash or by transfer. Door-to-door bookings and exclusive trips. */
    @PostMapping("/api/v1/admin/bookings/{bookingId}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentConfirmationResponse recordPayment(@PathVariable Long bookingId,
                                                     @Valid @RequestBody RecordPaymentRequest request,
                                                     @AuthenticationPrincipal AuthenticatedUser admin) {
        return PaymentConfirmationResponse.from(payments.recordManual(bookingId, request.method(), admin.userId()));
    }

    /**
     * "Devolver el dinero": the whole online payment of a cancelled booking, or one that came too late.
     * If the provider takes its time, the status does not change until it gives notice.
     */
    @PostMapping("/api/v1/admin/bookings/{bookingId}/refunds")
    @ResponseStatus(HttpStatus.CREATED)
    public RefundResponse refund(@PathVariable Long bookingId, @AuthenticationPrincipal AuthenticatedUser admin) {
        return new RefundResponse(payments.refund(bookingId, admin.userId()));
    }
}
