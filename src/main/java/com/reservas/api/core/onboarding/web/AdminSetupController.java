package com.reservas.api.core.onboarding.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.core.onboarding.service.SetupProgress;
import com.reservas.api.core.onboarding.service.SetupProgress.Steps;

/** "Primeros pasos" of a new company. Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
public class AdminSetupController {

    private final SetupProgress progress;

    public AdminSetupController(SetupProgress progress) {
        this.progress = progress;
    }

    @GetMapping("/api/v1/admin/company/setup")
    public Steps setup() {
        return progress.current();
    }
}
