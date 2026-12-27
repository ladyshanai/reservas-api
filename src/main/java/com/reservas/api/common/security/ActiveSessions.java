package com.reservas.api.common.security;

import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Component;

/** Open sessions of each user, by id because their name and role can change. In memory, like the sessions themselves. */
@Component
public class ActiveSessions {

    private final SessionRegistry registry;

    public ActiveSessions(SessionRegistry registry) {
        this.registry = registry;
    }

    public void opened(String sessionId, AuthenticatedUser user) {
        registry.registerNewSession(sessionId, user.userId());
    }

    /** Closes every session of that user but the current one: their next request answers 401. */
    public void closeOthers(String currentSessionId, AuthenticatedUser user) {
        registry.getAllSessions(user.userId(), false).stream()
                .filter(session -> !session.getSessionId().equals(currentSessionId))
                .forEach(SessionInformation::expireNow);
    }

    public void closeAll(Long userId) {
        registry.getAllSessions(userId, false).forEach(SessionInformation::expireNow);
    }
}
