package com.intellihire.controller;

import com.intellihire.config.OpenApiConfig;
import com.intellihire.dto.AuthResponseDTO;
import com.intellihire.dto.ForgotPasswordRequestDTO;
import com.intellihire.dto.LoginRequestDTO;
import com.intellihire.dto.MessageResponseDTO;
import com.intellihire.dto.RegisterRequestDTO;
import com.intellihire.dto.ResendOtpRequestDTO;
import com.intellihire.dto.ResetPasswordRequestDTO;
import com.intellihire.dto.UserResponseDTO;
import com.intellihire.dto.VerifyEmailRequestDTO;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Authentication", description = "User registration, JWT login/logout, profile lookup, and password reset.")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * Registers a new user account and issues a JWT access token.
     */
    @Operation(
            summary = "Register a new user account",
            description = "Creates a new user account (CANDIDATE or RECRUITER), hashes the password with BCrypt, and returns a JWT access token. Public endpoint."
    )
    @SecurityRequirements
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "User registered successfully",
                    content = @Content(schema = @Schema(implementation = AuthResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Validation error or invalid role",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Email already registered",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    })
    @PostMapping("/register")
    public ResponseEntity<AuthResponseDTO> register(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Registration payload (fullName, valid email, password min 8 chars, optional role)",
                    required = true,
                    content = @Content(examples = @ExampleObject(
                            name = "CandidateRegistration",
                            value = "{\"fullName\":\"Prem Mishra\",\"email\":\"prem@example.com\",\"password\":\"StrongPass123!\",\"role\":\"CANDIDATE\"}"
                    ))
            )
            @Valid @RequestBody RegisterRequestDTO request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    /**
     * Authenticates a user and issues a JWT access token.
     */
    @Operation(
            summary = "Authenticate user and obtain JWT",
            description = "Validates email/password credentials and issues a Bearer JWT access token. Public endpoint."
    )
    @SecurityRequirements
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Login successful",
                    content = @Content(schema = @Schema(implementation = AuthResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Validation error",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Invalid credentials or disabled account",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    })
    @PostMapping("/login")
    public ResponseEntity<AuthResponseDTO> login(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "User login credentials",
                    required = true,
                    content = @Content(examples = @ExampleObject(
                            value = "{\"email\":\"prem@example.com\",\"password\":\"StrongPass123!\"}"
                    ))
            )
            @Valid @RequestBody LoginRequestDTO request
    ) {
        return ResponseEntity.ok(authService.login(request));
    }

    /**
     * Revokes the caller's Bearer JWT token.
     */
    @Operation(
            summary = "Logout and revoke active JWT",
            description = "Revokes the caller's Bearer JWT token so it can no longer be used. Requires authentication."
    )
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Token revoked successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required or token invalid",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    })
    @PostMapping("/logout")
    public ResponseEntity<MessageResponseDTO> logout(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader
    ) {
        return ResponseEntity.ok(authService.logout(authorizationHeader));
    }

    /**
     * Returns the profile of the currently authenticated user without sensitive credentials.
     */
    @Operation(
            summary = "Get current authenticated user",
            description = "Returns the authenticated user's profile summary without password credentials. Requires authentication."
    )
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Current user retrieved",
                    content = @Content(schema = @Schema(implementation = UserResponseDTO.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    })
    @GetMapping("/me")
    public ResponseEntity<UserResponseDTO> getCurrentUser(Authentication authentication) {
        return ResponseEntity.ok(authService.getCurrentUser(authentication.getName()));
    }

    /**
     * Generates an expiring single-use password reset token if the account exists.
     */
    @Operation(
            summary = "Request password reset token",
            description = "Generates an expiring single-use password reset token for existing accounts without leaking account existence. Public endpoint."
    )
    @SecurityRequirements
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Reset request processed"),
            @ApiResponse(responseCode = "400", description = "Invalid email format",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    })
    @PostMapping("/forgot-password")
    public ResponseEntity<MessageResponseDTO> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequestDTO request
    ) {
        return ResponseEntity.ok(authService.forgotPassword(request));
    }

    /**
     * Resets the user's password using a valid single-use reset token.
     */
    @Operation(
            summary = "Reset password using token",
            description = "Validates a single-use password reset token and updates the user's BCrypt password. Public endpoint."
    )
    @SecurityRequirements
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Password updated successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid/expired token or weak password",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    })
    @PostMapping("/reset-password")
    public ResponseEntity<MessageResponseDTO> resetPassword(
            @Valid @RequestBody ResetPasswordRequestDTO request
    ) {
        return ResponseEntity.ok(authService.resetPassword(request));
    }

    /**
     * Verifies a newly registered user's email address with a 6-digit OTP.
     */
    @Operation(
            summary = "Verify email using 6-digit OTP",
            description = "Validates an active, single-use 6-digit OTP sent to the user's email (expires in 5 minutes) and marks the account emailVerified=true. Public endpoint."
    )
    @SecurityRequirements
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Email verified successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid, expired, or already-used OTP",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "429", description = "Maximum verification attempts exceeded",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    })
    @PostMapping("/verify-email")
    public ResponseEntity<MessageResponseDTO> verifyEmail(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Registered email and 6-digit OTP code",
                    required = true,
                    content = @Content(examples = @ExampleObject(
                            value = "{\"email\":\"prem@example.com\",\"otp\":\"482910\"}"
                    ))
            )
            @Valid @RequestBody VerifyEmailRequestDTO request
    ) {
        return ResponseEntity.ok(authService.verifyEmail(request));
    }

    /**
     * Resends a fresh 6-digit verification OTP subject to cooldown and hourly limits.
     */
    @Operation(
            summary = "Resend email verification OTP",
            description = "Generates and emails a fresh 6-digit OTP to an unverified user, enforcing resend cooldown and hourly caps. Public endpoint."
    )
    @SecurityRequirements
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "OTP dispatched"),
            @ApiResponse(responseCode = "400", description = "Invalid email or email already verified",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "User not found"),
            @ApiResponse(responseCode = "429", description = "Resend cooldown or hourly limit exceeded",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    })
    @PostMapping("/resend-otp")
    public ResponseEntity<MessageResponseDTO> resendOtp(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Registered email awaiting verification",
                    required = true,
                    content = @Content(examples = @ExampleObject(
                            value = "{\"email\":\"prem@example.com\"}"
                    ))
            )
            @Valid @RequestBody ResendOtpRequestDTO request
    ) {
        return ResponseEntity.ok(authService.resendOtp(request));
    }
}
