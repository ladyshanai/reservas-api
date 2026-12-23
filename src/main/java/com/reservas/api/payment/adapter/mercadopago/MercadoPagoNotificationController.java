package com.reservas.api.payment.adapter.mercadopago;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.exception.BusinessException;
import com.reservas.api.common.web.PublicApi;
import com.reservas.api.payment.service.PaymentService;

/**
 * Notices of Mercado Pago (webhook) about an order. The body is not even read: the signature proves who calls,
 * and the state of the order is asked to Mercado Pago. Any error makes Mercado Pago send the notice again.
 */
@RestController
@ConditionalOnProperty(name = "app.payments.provider", havingValue = "mercadopago")
public class MercadoPagoNotificationController {

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoNotificationController.class);
    private static final String ORDER = "order";

    private final MercadoPagoSignature signature;
    private final PaymentService payments;

    MercadoPagoNotificationController(MercadoPagoSignature signature, PaymentService payments) {
        this.signature = signature;
        this.payments = payments;
    }

    @PostMapping(PublicApi.PAYMENT_NOTIFICATIONS)
    @ResponseStatus(HttpStatus.OK)
    public void receive(@RequestParam("data.id") String dataId, @RequestParam String type,
                        @RequestHeader(name = "x-signature", required = false) String xSignature,
                        @RequestHeader(name = "x-request-id", required = false) String requestId) {
        if (!signature.isValid(xSignature, requestId, dataId)) {
            log.warn("Aviso de pago con firma inválida: se descarta.");
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "La firma del aviso no es válida.");
        }
        if (ORDER.equals(type)) {
            payments.refresh(dataId);
        }
    }
}
