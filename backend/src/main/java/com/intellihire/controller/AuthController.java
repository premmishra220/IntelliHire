package com.intellihire.controller;

import com.intellihire.dto.AuthResponseDTO;
import com.intellihire.dto.ForgotPasswordRequestDTO;
import com.intellihire.dto.LoginRequestDTO;
import com.intellihire.dto.MessageResponseDTO;
import com.intellihire.dto.RegisterRequestDTO;
import com.intellihire.dto.ResetPasswordRequestDTO;
import com.intellihire.dto.UserResponseDTO;
import com.intellihire.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing authentication, session management, and password reset endpoints.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * Registers a new user account and issues a JWT access token.
     */
    @PostMapping("/register")
    public ResponseEntity<AuthResponseDTO> register(@Valid @RequestBody RegisterRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    /**
     * Authenticates a user and issues a JWT access token.
     */
    @PostMapping("/login")
    public ResponseEntity<AuthResponseDTO> login(@Valid @RequestBody LoginRequestDTO request) {
        return ResponseEntity.ok(authService.login(request));
    }

    /**
     * Revokes the caller's Bearer JWT token.
     */
    @PostMapping("/logout")
    public ResponseEntity<MessageResponseDTO> logout(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader
    ) {
        return ResponseEntity.ok(authService.logout(authorizationHeader));
    }

    /**
     * Returns the profile of the currently authenticated user without sensitive credentials.
     */
    @GetMapping("/me")
    public ResponseEntity<UserResponseDTO> getCurrentUser(Authentication authentication) {
        return ResponseEntity.ok(authService.getCurrentUser(authentication.getName()));
    }

    /**
     * Generates an expiring single-use password reset token if the account exists.
     */
    @PostMapping("/forgot-password")
    public ResponseEntity<MessageResponseDTO> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequestDTO request
    ) {
        return ResponseEntity.ok(authService.forgotPassword(request));
    }

    /**
     * Resets the user's password using a valid single-use reset token.
     */
    @PostMapping("/reset-password")
    public ResponseEntity<MessageResponseDTO> resetPassword(
            @Valid @RequestBody ResetPasswordRequestDTO request
    ) {
        return ResponseEntity.ok(authService.resetPassword(request));
    }
}
