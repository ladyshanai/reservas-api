package com.reservas.api.payment.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.web.CompanyAddress;
import com.reservas.api.common.web.PublicApi;
import com.reservas.api.core.bookingaccess.web.BrowserKeyCookie;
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
    private final BrowserKeyCookie cookie;
    private final CompanyAddress addresses;

    public PublicPaymentController(PaymentService payments, BrowserKeyCookie cookie, CompanyAddress addresses) {
        this.payments = payments;
        this.cookie = cookie;
        this.addresses = addresses;
    }

    @PostMapping("/checkouts")
    @ResponseStatus(HttpStatus.CREATED)
    public CheckoutResponse checkout(@PathVariable String slug, @PathVariable String code, @Valid @RequestBody StartCheckoutRequest request,
                                     HttpServletRequest http) {
        return new CheckoutResponse(payments.checkout(code, cookie.read(http), request.email(),
                addresses.webOf(slug, http)));
    }

    @PostMapping("/payment-confirmations")
    public PaymentConfirmationResponse confirm(@PathVariable String code, HttpServletRequest http) {
        return PaymentConfirmationResponse.from(payments.confirm(code, cookie.read(http)));
    }
}
