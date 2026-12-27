package com.reservas.api.payment.adapter.mercadopago;

import java.math.BigDecimal;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * An order as the Orders API answers it. Only the fields this app uses.
 *
 * @param currency the API may leave it out: an order is always in the currency of the seller's country
 */
record MercadoPagoOrder(String id, String status,
                        @JsonProperty("external_reference") String externalReference,
                        @JsonProperty("total_amount") BigDecimal totalAmount,
                        String currency,
                        @JsonProperty("checkout_url") String checkoutUrl,
                        @JsonProperty("user_id") String userId) {

    /** Body that creates a Checkout Pro order. Amounts travel as text, as the API asks. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record NewOrder(String type,
                    @JsonProperty("processing_mode") String processingMode,
                    @JsonProperty("external_reference") String externalReference,
                    @JsonProperty("total_amount") String totalAmount,
                    @JsonProperty("expiration_time") String expirationTime,
                    Payer payer, List<Item> items, Config config) {
    }

    record Payer(String email) {
    }

    record Item(String title, @JsonProperty("unit_price") String unitPrice, int quantity) {
    }

    record Config(Online online, @JsonProperty("payment_method") PaymentMethod paymentMethod) {
    }

    /** @param autoReturn null if the customer comes back with the button of Mercado Pago instead of on its own */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Online(@JsonProperty("success_url") String successUrl,
                  @JsonProperty("failure_url") String failureUrl,
                  @JsonProperty("pending_url") String pendingUrl,
                  @JsonProperty("auto_return") String autoReturn) {
    }

    record PaymentMethod(@JsonProperty("not_allowed_types") List<String> notAllowedTypes) {
    }
}
