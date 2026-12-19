package com.zeelshah.cloudmemory.security;

import com.zeelshah.cloudmemory.exception.AuthenticationFailedException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/** Runs before every protected endpoint and rejects requests that do not carry a valid bearer token. */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    public static final String CURRENT_USER = "currentUser";
    public static final String CURRENT_TOKEN = "currentToken";

    private final TokenService tokenService;

    public AuthInterceptor(TokenService tokenService) {
        this.tokenService = tokenService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new AuthenticationFailedException("Missing bearer token");
        }
        String token = header.substring("Bearer ".length()).trim();
        AuthenticatedUser user = tokenService.resolve(token)
                .orElseThrow(() -> new AuthenticationFailedException("Invalid or expired token"));
        request.setAttribute(CURRENT_USER, user);
        request.setAttribute(CURRENT_TOKEN, token);
        return true;
    }
}
