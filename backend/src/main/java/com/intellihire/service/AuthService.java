package com.intellihire.service;

import com.intellihire.dto.AuthResponseDTO;
import com.intellihire.dto.ForgotPasswordRequestDTO;
import com.intellihire.dto.LoginRequestDTO;
import com.intellihire.dto.MessageResponseDTO;
import com.intellihire.dto.RegisterRequestDTO;
import com.intellihire.dto.ResendOtpRequestDTO;
import com.intellihire.dto.ResetPasswordRequestDTO;
import com.intellihire.dto.UserResponseDTO;
import com.intellihire.dto.VerifyEmailRequestDTO;
import com.intellihire.entity.AuditAction;
import com.intellihire.entity.PasswordResetToken;
import com.intellihire.entity.RevokedToken;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.PasswordResetTokenRepository;
import com.intellihire.repository.RevokedTokenRepository;
import com.intellihire.repository.UserRepository;
import io.jsonwebtoken.JwtException;
import jakarta.persistence.EntityNotFoundException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service encapsulating user registration, login, logout token revocation,
 * current-user lookup, and secure password reset flows.
 */
@Service
public class AuthService {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final int RESET_TOKEN_BYTES = 32;

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final RevokedTokenRepository revokedTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final PasswordResetNotifier passwordResetNotifier;
    private final EmailService emailService;
    private final EmailOtpService emailOtpService;
    private final AuditService auditService;
    private final long resetExpirationMinutes;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(
            UserRepository userRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            RevokedTokenRepository revokedTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthenticationManager authenticationManager,
            PasswordResetNotifier passwordResetNotifier,
            long resetExpirationMinutes
    ) {
        this(
                userRepository,
                passwordResetTokenRepository,
                revokedTokenRepository,
                passwordEncoder,
                jwtService,
                authenticationManager,
                passwordResetNotifier,
                null,
                null,
                null,
                resetExpirationMinutes
        );
    }

    public AuthService(
            UserRepository userRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            RevokedTokenRepository revokedTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthenticationManager authenticationManager,
            PasswordResetNotifier passwordResetNotifier,
            EmailService emailService,
            long resetExpirationMinutes
    ) {
        this(
                userRepository,
                passwordResetTokenRepository,
                revokedTokenRepository,
                passwordEncoder,
                jwtService,
                authenticationManager,
                passwordResetNotifier,
                emailService,
                null,
                null,
                resetExpirationMinutes
        );
    }

    public AuthService(
            UserRepository userRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            RevokedTokenRepository revokedTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthenticationManager authenticationManager,
            PasswordResetNotifier passwordResetNotifier,
            EmailService emailService,
            EmailOtpService emailOtpService,
            long resetExpirationMinutes
    ) {
        this(
                userRepository,
                passwordResetTokenRepository,
                revokedTokenRepository,
                passwordEncoder,
                jwtService,
                authenticationManager,
                passwordResetNotifier,
                emailService,
                emailOtpService,
                null,
                resetExpirationMinutes
        );
    }

    @Autowired
    public AuthService(
            UserRepository userRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            RevokedTokenRepository revokedTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthenticationManager authenticationManager,
            PasswordResetNotifier passwordResetNotifier,
            EmailService emailService,
            EmailOtpService emailOtpService,
            AuditService auditService,
            @Value("${intellihire.security.password-reset.expiration-minutes:15}") long resetExpirationMinutes
    ) {
        this.userRepository = userRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.revokedTokenRepository = revokedTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
        this.passwordResetNotifier = passwordResetNotifier;
        this.emailService = emailService;
        this.emailOtpService = emailOtpService;
        this.auditService = auditService;
        this.resetExpirationMinutes = resetExpirationMinutes;
    }

    /**
     * Registers a new user with BCrypt password hashing and returns a signed JWT.
     */
    @Transactional
    public AuthResponseDTO register(RegisterRequestDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("Registration request must not be null");
        }
        String fullName = requireNonBlank(request.getFullName(), "Full name must not be null or blank");
        String email = normalizeEmail(request.getEmail());
        String rawPassword = requireNonBlank(request.getPassword(), "Password must not be null or blank");

        Role role = request.getRole() == null ? Role.CANDIDATE : request.getRole();
        if (role == Role.ADMIN) {
            throw new IllegalArgumentException("Self-registration as ADMIN is not permitted");
        }

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException("An account with email '" + email + "' already exists");
        }

        User user = new User(fullName, email, passwordEncoder.encode(rawPassword), role);
        user.setEmailVerified(false);
        User saved = userRepository.save(user);
        String token = jwtService.generateToken(saved);
        if (emailOtpService != null) {
            emailOtpService.issueRegistrationOtp(saved);
        } else if (emailService != null) {
            emailService.sendRegistrationConfirmation(saved.getEmail(), saved.getFullName(), saved.getRole());
        }
        if (auditService != null) {
            auditService.recordForUser(
                    saved,
                    AuditAction.USER_REGISTERED,
                    "User",
                    saved.getId(),
                    "Registered user account with role " + saved.getRole()
            );
        }

        return new AuthResponseDTO(token, "Bearer", jwtService.getJwtExpirationMs(), toUserResponse(saved));
    }

    /**
     * Authenticates a user using Spring Security and returns a signed JWT.
     */
    @Transactional(readOnly = true)
    public AuthResponseDTO login(LoginRequestDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("Login request must not be null");
        }
        String email = normalizeEmail(request.getEmail());
        String rawPassword = requireNonBlank(request.getPassword(), "Password must not be null or blank");

        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, rawPassword));

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new EntityNotFoundException("User not found with email: " + email));

        if (user.getRole() != Role.ADMIN && !user.isEmailVerified()) {
            throw new AccessDeniedException(
                    "Email address is not verified. Please verify your email using the 6-digit OTP before logging in."
            );
        }

        String token = jwtService.generateToken(user);
        if (auditService != null) {
            auditService.recordForUser(
                    user,
                    AuditAction.USER_LOGIN_SUCCESS,
                    "User",
                    user.getId(),
                    "User logged in successfully"
            );
        }
        return new AuthResponseDTO(token, "Bearer", jwtService.getJwtExpirationMs(), toUserResponse(user));
    }

    /**
     * Verifies a newly registered user's email address with a 6-digit OTP.
     */
    public MessageResponseDTO verifyEmail(VerifyEmailRequestDTO request) {
        if (emailOtpService == null) {
            throw new IllegalStateException("Email OTP verification service is not configured");
        }
        return emailOtpService.verifyEmail(request);
    }

    /**
     * Resends an expiring 6-digit email verification OTP subject to rate limits.
     */
    public MessageResponseDTO resendOtp(ResendOtpRequestDTO request) {
        if (emailOtpService == null) {
            throw new IllegalStateException("Email OTP verification service is not configured");
        }
        return emailOtpService.resendOtp(request);
    }

    /**
     * Revokes the caller's current JWT so it cannot be reused prior to expiration.
     */
    @Transactional
    public MessageResponseDTO logout(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith(BEARER_PREFIX)) {
            throw new IllegalArgumentException("Authorization Bearer token is required for logout");
        }
        String token = authorizationHeader.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            throw new IllegalArgumentException("Authorization Bearer token must not be empty");
        }

        try {
            LocalDateTime expiresAt = jwtService.extractExpiration(token);
            String tokenHash = jwtService.hashToken(token);
            if (!revokedTokenRepository.existsByTokenHash(tokenHash)) {
                revokedTokenRepository.save(new RevokedToken(tokenHash, expiresAt));
            }
        } catch (JwtException ex) {
            throw new IllegalArgumentException("Invalid or expired JWT token");
        } finally {
            SecurityContextHolder.clearContext();
        }

        return new MessageResponseDTO("Logged out successfully");
    }

    /**
     * Returns the safe profile of the currently authenticated user.
     */
    @Transactional(readOnly = true)
    public UserResponseDTO getCurrentUser(String email) {
        String normalizedEmail = normalizeEmail(email);
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new EntityNotFoundException("Authenticated user not found: " + normalizedEmail));
        return toUserResponse(user);
    }

    /**
     * Initiates password reset by generating an expiring single-use token without leaking
     * account existence or raw tokens in the HTTP response.
     */
    @Transactional
    public MessageResponseDTO forgotPassword(ForgotPasswordRequestDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("Forgot password request must not be null");
        }
        String email = normalizeEmail(request.getEmail());

        userRepository.findByEmailIgnoreCase(email)
                .filter(User::isEnabled)
                .ifPresent(user -> {
                    List<PasswordResetToken> activeTokens = passwordResetTokenRepository.findByUserIdAndUsedFalse(user.getId());
                    for (PasswordResetToken existing : activeTokens) {
                        existing.setUsed(true);
                    }
                    if (!activeTokens.isEmpty()) {
                        passwordResetTokenRepository.saveAll(activeTokens);
                    }

                    String rawToken = generateSecureToken();
                    LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(resetExpirationMinutes);
                    PasswordResetToken resetToken = new PasswordResetToken(
                            jwtService.hashToken(rawToken),
                            user,
                            expiresAt
                    );
                    passwordResetTokenRepository.save(resetToken);
                    passwordResetNotifier.sendResetToken(user.getEmail(), rawToken, expiresAt);
                });

        return new MessageResponseDTO(
                "If an account exists for that email, password reset instructions have been processed."
        );
    }

    /**
     * Completes a password reset using a valid, unexpired, single-use token.
     */
    @Transactional
    public MessageResponseDTO resetPassword(ResetPasswordRequestDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("Reset password request must not be null");
        }
        String rawToken = requireNonBlank(request.getToken(), "Reset token must not be null or blank");
        String newPassword = requireNonBlank(request.getNewPassword(), "New password must not be null or blank");

        String tokenHash = jwtService.hashToken(rawToken);
        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new IllegalArgumentException("Invalid password reset token"));

        if (resetToken.isUsed()) {
            throw new IllegalArgumentException("Password reset token has already been used");
        }
        if (resetToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Password reset token has expired");
        }

        User user = resetToken.getUser();
        if (!user.isEnabled()) {
            throw new IllegalArgumentException("User account is disabled and cannot reset password");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        resetToken.setUsed(true);
        passwordResetTokenRepository.save(resetToken);

        return new MessageResponseDTO("Password has been reset successfully");
    }

    private UserResponseDTO toUserResponse(User user) {
        return new UserResponseDTO(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.isEnabled(),
                user.isEmailVerified(),
                user.getCreatedAt()
        );
    }

    private String generateSecureToken() {
        byte[] bytes = new byte[RESET_TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String normalizeEmail(String email) {
        return requireNonBlank(email, "Email must not be null or blank").toLowerCase(Locale.ROOT);
    }

    private String requireNonBlank(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }
}
