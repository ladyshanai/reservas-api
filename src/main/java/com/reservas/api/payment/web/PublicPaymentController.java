package com.reservas.api.payment.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.web.ClientIp;
import com.reservas.api.common.web.PublicApi;
import com.reservas.api.payment.service.PaymentService;
import com.reservas.api.payment.web.dto.CheckoutResponse;
import com.reservas.api.payment.web.dto.PaymentConfirmationResponse;
import com.reservas.api.payment.web.dto.StartCheckoutRequest;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** Customers pay their fixed-price bookings: start the checkout, then confirm when they come back. */
@RestController
@RequestMapping(PublicApi.BASE + "/bookings/{code}")
public class PublicPaymentController {

    private final PaymentService payments;

    public PublicPaymentController(PaymentService payments) {
        this.payments = payments;
    }

    @PostMapping("/checkouts")
    @ResponseStatus(HttpStatus.CREATED)
    public CheckoutResponse checkout(@PathVariable String code, @Valid @RequestBody StartCheckoutRequest request,
                                     HttpServletRequest http) {
        return new CheckoutResponse(payments.checkout(code, request.phone(), request.email(), ClientIp.of(http)));
    }

    @PostMapping("/payment-confirmations")
    public PaymentConfirmationResponse confirm(@PathVariable String code, HttpServletRequest http) {
        return PaymentConfirmationResponse.from(payments.confirm(code, ClientIp.of(http)));
    }
}
