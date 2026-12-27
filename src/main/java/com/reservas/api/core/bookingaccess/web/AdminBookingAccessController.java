package com.reservas.api.core.bookingaccess.web;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.bookingaccess.service.AccessCodes;
import com.reservas.api.core.bookingaccess.web.dto.AccessCodeResponse;
import com.reservas.api.core.bookingaccess.web.dto.IssueAccessCodeRequest;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
public class AdminBookingAccessController {

    private final AccessCodes accessCodes;

    public AdminBookingAccessController(AccessCodes accessCodes) {
        this.accessCodes = accessCodes;
    }

    /** "Código de acceso": the company dictates it to the customer once it knows who they are. */
    @PostMapping("/api/v1/admin/bookings/{bookingId}/access-codes")
    @ResponseStatus(HttpStatus.CREATED)
    public AccessCodeResponse issue(@PathVariable Long bookingId, @RequestBody IssueAccessCodeRequest request,
                                    @AuthenticationPrincipal AuthenticatedUser admin) {
        return AccessCodeResponse.from(
                accessCodes.issueByCompany(bookingId, request.revokePrevious(), admin.userId()));
    }
}
