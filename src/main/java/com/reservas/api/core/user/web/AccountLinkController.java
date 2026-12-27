package com.reservas.api.core.user.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.web.PublicApi;
import com.reservas.api.core.user.service.AccountLinks;
import com.reservas.api.core.user.service.AccountLinks.LinkOwner;
import com.reservas.api.core.user.web.dto.AccountLinkRequest;
import com.reservas.api.core.user.web.dto.ChoosePasswordRequest;

import jakarta.validation.Valid;

/** Someone of the staff chooses their password with the link they were given, without a session. */
@RestController
@RequestMapping(PublicApi.BASE + "/account-links")
public class AccountLinkController {

    private final AccountLinks links;

    public AccountLinkController(AccountLinks links) {
        this.links = links;
    }

    /** Whose link it is. It does not use it up. */
    @PostMapping("/lookups")
    public LinkOwner lookUp(@Valid @RequestBody AccountLinkRequest request) {
        return links.ownerOf(request.key());
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void choosePassword(@Valid @RequestBody ChoosePasswordRequest request) {
        links.choosePassword(request.key(), request.newPassword());
    }
}
