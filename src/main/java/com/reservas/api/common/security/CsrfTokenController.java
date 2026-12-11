package com.reservas.api.common.security;

import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Issues the CSRF token cookie. The frontend calls it on load and after each login. */
@RestController
public class CsrfTokenController {

    @GetMapping("/api/v1/csrf-token")
    public ResponseEntity<Void> csrfToken(CsrfToken token) {
        token.getToken(); // forces the cookie to be written
        return ResponseEntity.noContent().build();
    }
}
