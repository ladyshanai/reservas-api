package com.reservas.api.core.offering.web;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The endpoint (or every one of the controller) belongs to a service: if the company has it disabled, it answers 404
 * before reaching the controller (see {@link OfferingAccessInterceptor}). A service that is closing still answers:
 * taking new bookings is decided further in, where the booking is made.
 */
@Documented
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresOffering {

    /** Code of the offering. */
    String value();
}
