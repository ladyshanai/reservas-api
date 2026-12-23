package com.reservas.api.common.web;

/** Header with the UUID that identifies a request, so sending it again does not repeat its effect. Optional. */
public final class IdempotencyKey {

    public static final String HEADER = "Idempotency-Key";

    private IdempotencyKey() {
    }
}
