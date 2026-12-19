package com.zeelshah.cloudmemory.service;

import com.zeelshah.cloudmemory.dto.LoginResponse;
import com.zeelshah.cloudmemory.exception.AuthenticationFailedException;
import com.zeelshah.cloudmemory.exception.InvalidRequestException;
import com.zeelshah.cloudmemory.model.Role;
import com.zeelshah.cloudmemory.model.SecurityOperation;
import com.zeelshah.cloudmemory.model.UserAccount;
import com.zeelshah.cloudmemory.repository.UserAccountRepository;
import com.zeelshah.cloudmemory.security.AuthenticatedUser;
import com.zeelshah.cloudmemory.security.TokenService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserAccountRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final SecurityLogService securityLog;
    // Compared against when the username is unknown, so a missing user and a wrong password take the same time.
    private final String decoyHash;

    public UserService(UserAccountRepository users, PasswordEncoder passwordEncoder,
                       TokenService tokenService, SecurityLogService securityLog) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.securityLog = securityLog;
        this.decoyHash = passwordEncoder.encode("decoy-password-for-timing");
    }

    @Transactional
    public void register(String username, String password) {
        if (users.existsByUsername(username)) {
            throw new InvalidRequestException("Username is already taken");
        }
        users.save(new UserAccount(username, passwordEncoder.encode(password), Role.USER));
        securityLog.record(username, SecurityOperation.REGISTER, true, "Account created");
    }

    @Transactional(readOnly = true)
    public LoginResponse login(String username, String password) {
        UserAccount account = users.findByUsername(username).orElse(null);
        String hashToCheck = account == null ? decoyHash : account.getPasswordHash();
        boolean passwordMatches = passwordEncoder.matches(password, hashToCheck);
        if (account == null || !passwordMatches) {
            securityLog.record(username, SecurityOperation.LOGIN, false, "Wrong username or password");
            throw new AuthenticationFailedException("Invalid username or password");
        }
        AuthenticatedUser user = new AuthenticatedUser(account.getUsername(), account.getRole());
        securityLog.record(username, SecurityOperation.LOGIN, true, "Signed in");
        return new LoginResponse(tokenService.issueToken(user), user.username(), user.role(),
                tokenService.lifetimeMinutes());
    }

    public void logout(AuthenticatedUser user, String token) {
        tokenService.revoke(token);
        securityLog.record(user.username(), SecurityOperation.LOGOUT, true, "Signed out");
    }

    @Transactional
    public void createAdminIfMissing(String username, String password) {
        if (!users.existsByUsername(username)) {
            users.save(new UserAccount(username, passwordEncoder.encode(password), Role.ADMIN));
        }
    }
}
