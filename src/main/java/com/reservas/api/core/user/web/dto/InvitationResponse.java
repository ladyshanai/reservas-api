package com.reservas.api.core.user.web.dto;

import com.reservas.api.core.user.service.AccountLinks.IssuedLink;
import com.reservas.api.core.user.service.TeamService.Invitation;

public record InvitationResponse(TeamMemberResponse member, IssuedLink link) {

    public static InvitationResponse from(Invitation invitation) {
        return new InvitationResponse(TeamMemberResponse.from(invitation.member()), invitation.link());
    }
}
