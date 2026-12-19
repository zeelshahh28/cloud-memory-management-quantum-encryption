package com.zeelshah.cloudmemory.controller;

import com.zeelshah.cloudmemory.dto.LoginRequest;
import com.zeelshah.cloudmemory.dto.LoginResponse;
import com.zeelshah.cloudmemory.dto.MessageResponse;
import com.zeelshah.cloudmemory.dto.RegisterRequest;
import com.zeelshah.cloudmemory.security.AuthInterceptor;
import com.zeelshah.cloudmemory.security.AuthenticatedUser;
import com.zeelshah.cloudmemory.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse register(@Valid @RequestBody RegisterRequest request) {
        userService.register(request.username(), request.password());
        return new MessageResponse("Account created");
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return userService.login(request.username(), request.password());
    }

    @PostMapping("/logout")
    public MessageResponse logout(@RequestAttribute(AuthInterceptor.CURRENT_USER) AuthenticatedUser user,
                                  @RequestAttribute(AuthInterceptor.CURRENT_TOKEN) String token) {
        userService.logout(user, token);
        return new MessageResponse("Signed out");
    }
}
