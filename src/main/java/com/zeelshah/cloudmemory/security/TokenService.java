package com.zeelshah.cloudmemory.security;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Issues and checks session tokens. A token is 32 random bytes handed out at login.
 * Sessions live in memory, so they end when the application restarts.
 */
@Component
public class TokenService {

    private static final Duration LIFETIME = Duration.ofMinutes(60);

    private record Session(AuthenticatedUser user, Instant expiresAt) {
    }

    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    public String issueToken(AuthenticatedUser user) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sessions.put(token, new Session(user, Instant.now().plus(LIFETIME)));
        return token;
    }

    public Optional<AuthenticatedUser> resolve(String token) {
        Session session = sessions.get(token);
        if (session == null) {
            return Optional.empty();
        }
        if (session.expiresAt().isBefore(Instant.now())) {
            sessions.remove(token);
            return Optional.empty();
        }
        return Optional.of(session.user());
    }

    public void revoke(String token) {
        sessions.remove(token);
    }

    public long lifetimeMinutes() {
        return LIFETIME.toMinutes();
    }
}
