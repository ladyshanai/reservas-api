package com.reservas.api.core.bookingaccess.web.dto;

/** @param revokePrevious the customer lost their device: every access given until now ends */
public record IssueAccessCodeRequest(boolean revokePrevious) {
}
