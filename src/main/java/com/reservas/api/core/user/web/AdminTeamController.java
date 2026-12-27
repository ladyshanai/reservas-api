package com.reservas.api.core.user.web;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.user.service.AccountLinks.IssuedLink;
import com.reservas.api.core.user.service.TeamService;
import com.reservas.api.core.user.web.dto.InvitationResponse;
import com.reservas.api.core.user.web.dto.InviteMemberRequest;
import com.reservas.api.core.user.web.dto.NewLinkRequest;
import com.reservas.api.core.user.web.dto.TeamMemberResponse;
import com.reservas.api.core.user.web.dto.UpdateMemberRequest;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
@RequestMapping("/api/v1/admin/team")
public class AdminTeamController {

    private final TeamService team;

    public AdminTeamController(TeamService team) {
        this.team = team;
    }

    @GetMapping
    public List<TeamMemberResponse> all() {
        return team.all().stream().map(TeamMemberResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InvitationResponse invite(@Valid @RequestBody InviteMemberRequest request,
                                     @AuthenticationPrincipal AuthenticatedUser admin) {
        return InvitationResponse.from(team.invite(request.toMember(), request.currentPassword(), admin));
    }

    /** currentPassword: not needed to deactivate an account. */
    @PatchMapping("/{userId}")
    public TeamMemberResponse change(@PathVariable Long userId, @Valid @RequestBody UpdateMemberRequest request,
                                     @AuthenticationPrincipal AuthenticatedUser admin) {
        return TeamMemberResponse.from(team.change(userId, request.toChange(), request.currentPassword(), admin));
    }

    /** For whoever forgot their password, or let the invitation expire. */
    @PostMapping("/{userId}/links")
    @ResponseStatus(HttpStatus.CREATED)
    public IssuedLink newLink(@PathVariable Long userId, @Valid @RequestBody NewLinkRequest request,
                              @AuthenticationPrincipal AuthenticatedUser admin) {
        return team.newLink(userId, request.currentPassword(), admin);
    }
}
