package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intellihire.dto.AuthResponseDTO;
import com.intellihire.dto.ForgotPasswordRequestDTO;
import com.intellihire.dto.LoginRequestDTO;
import com.intellihire.dto.MessageResponseDTO;
import com.intellihire.dto.RegisterRequestDTO;
import com.intellihire.dto.ResendOtpRequestDTO;
import com.intellihire.dto.ResetPasswordRequestDTO;
import com.intellihire.dto.UserResponseDTO;
import com.intellihire.dto.VerifyEmailRequestDTO;
import com.intellihire.entity.PasswordResetToken;
import com.intellihire.entity.RevokedToken;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.PasswordResetTokenRepository;
import com.intellihire.repository.RevokedTokenRepository;
import com.intellihire.repository.UserRepository;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {

    private UserRepository userRepository;
    private PasswordResetTokenRepository passwordResetTokenRepository;
    private RevokedTokenRepository revokedTokenRepository;
    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthenticationManager authenticationManager;
    private PasswordResetNotifier passwordResetNotifier;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        passwordResetTokenRepository = mock(PasswordResetTokenRepository.class);
        revokedTokenRepository = mock(RevokedTokenRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        byte[] keyBytes = new byte[32];
        new SecureRandom().nextBytes(keyBytes);
        jwtService = new JwtService(Base64.getEncoder().encodeToString(keyBytes), 3600_000L);
        authenticationManager = mock(AuthenticationManager.class);
        passwordResetNotifier = mock(PasswordResetNotifier.class);

        authService = new AuthService(
                userRepository,
                passwordResetTokenRepository,
                revokedTokenRepository,
                passwordEncoder,
                jwtService,
                authenticationManager,
                passwordResetNotifier,
                15L
        );
    }

    @Test
    void register_encryptsPasswordWithBCryptAndDefaultsToCandidate() {
        RegisterRequestDTO request = new RegisterRequestDTO(
                "  Prem Mishra  ",
                "  PREM@Example.com ",
                "StrongPass123!",
                null
        );
        when(userRepository.existsByEmailIgnoreCase("prem@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User saved = inv.getArgument(0);
            saved.setId(1L);
            saved.setCreatedAt(LocalDateTime.now());
            return saved;
        });

        AuthResponseDTO response = authService.register(request);

        assertThat(response.getAccessToken()).isNotBlank();
        assertThat(response.getTokenType()).isEqualTo("Bearer");
        assertThat(response.getUser().getEmail()).isEqualTo("prem@example.com");
        assertThat(response.getUser().getRole()).isEqualTo(Role.CANDIDATE);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getPassword()).isNotEqualTo("StrongPass123!");
        assertThat(passwordEncoder.matches("StrongPass123!", userCaptor.getValue().getPassword())).isTrue();
    }

    @Test
    void register_rejectsDuplicateEmailAndAdminSelfRegistration() {
        when(userRepository.existsByEmailIgnoreCase("prem@example.com")).thenReturn(true);
        assertThatThrownBy(() -> authService.register(
                new RegisterRequestDTO("Prem", "prem@example.com", "StrongPass123!", Role.CANDIDATE)
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists");

        assertThatThrownBy(() -> authService.register(
                new RegisterRequestDTO("Admin", "admin@example.com", "StrongPass123!", Role.ADMIN)
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ADMIN");

        verify(userRepository, never()).save(any());
    }

    @Test
    void login_returnsJwtOnSuccessAndThrowsOnInvalidCredentials() {
        User user = new User("Prem Mishra", "prem@example.com", passwordEncoder.encode("StrongPass123!"), Role.RECRUITER);
        user.setId(2L);
        when(userRepository.findByEmailIgnoreCase("prem@example.com")).thenReturn(Optional.of(user));

        AuthResponseDTO response = authService.login(new LoginRequestDTO("prem@example.com", "StrongPass123!"));

        assertThat(response.getAccessToken()).isNotBlank();
        assertThat(response.getUser().getRole()).isEqualTo(Role.RECRUITER);

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new BadCredentialsException("Bad credentials"));
        assertThatThrownBy(() -> authService.login(new LoginRequestDTO("prem@example.com", "WrongPass")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void logout_revokesTokenHashAndRejectsInvalidTokens() {
        User user = new User("Prem Mishra", "prem@example.com", "hash", Role.CANDIDATE);
        user.setId(3L);
        String token = jwtService.generateToken(user);
        String expectedHash = jwtService.hashToken(token);

        when(revokedTokenRepository.existsByTokenHash(expectedHash)).thenReturn(false);

        MessageResponseDTO result = authService.logout("Bearer " + token);

        assertThat(result.getMessage()).contains("Logged out");
        ArgumentCaptor<RevokedToken> revokedCaptor = ArgumentCaptor.forClass(RevokedToken.class);
        verify(revokedTokenRepository).save(revokedCaptor.capture());
        assertThat(revokedCaptor.getValue().getTokenHash()).isEqualTo(expectedHash);

        assertThatThrownBy(() -> authService.logout("Bearer invalid.jwt.token"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void getCurrentUser_returnsSafeProfileWithoutPassword() {
        User user = new User("Prem Mishra", "prem@example.com", "secret-hash", Role.ADMIN);
        user.setId(4L);
        when(userRepository.findByEmailIgnoreCase("prem@example.com")).thenReturn(Optional.of(user));

        UserResponseDTO profile = authService.getCurrentUser("PREM@example.com");

        assertThat(profile.getId()).isEqualTo(4L);
        assertThat(profile.getEmail()).isEqualTo("prem@example.com");
        assertThat(profile.getRole()).isEqualTo(Role.ADMIN);
    }

    @Test
    void forgotAndResetPassword_enforcesSingleUseAndExpiration() {
        User user = new User("Prem Mishra", "prem@example.com", passwordEncoder.encode("OldPass123!"), Role.CANDIDATE);
        user.setId(5L);

        when(userRepository.findByEmailIgnoreCase("prem@example.com")).thenReturn(Optional.of(user));
        when(passwordResetTokenRepository.findByUserIdAndUsedFalse(5L)).thenReturn(List.of());

        MessageResponseDTO forgotResponse = authService.forgotPassword(new ForgotPasswordRequestDTO("prem@example.com"));
        assertThat(forgotResponse.getMessage()).doesNotContain("token=");

        ArgumentCaptor<String> rawTokenCaptor = ArgumentCaptor.forClass(String.class);
        verify(passwordResetNotifier).sendResetToken(any(), rawTokenCaptor.capture(), any());
        String rawToken = rawTokenCaptor.getValue();

        ArgumentCaptor<PasswordResetToken> savedTokenCaptor = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(passwordResetTokenRepository).save(savedTokenCaptor.capture());
        PasswordResetToken storedToken = savedTokenCaptor.getValue();
        assertThat(storedToken.getTokenHash()).isNotEqualTo(rawToken);
        assertThat(storedToken.getTokenHash()).isEqualTo(jwtService.hashToken(rawToken));

        when(passwordResetTokenRepository.findByTokenHash(jwtService.hashToken(rawToken)))
                .thenReturn(Optional.of(storedToken));

        MessageResponseDTO resetResult = authService.resetPassword(new ResetPasswordRequestDTO(rawToken, "NewPass456!"));
        assertThat(resetResult.getMessage()).contains("successfully");
        assertThat(passwordEncoder.matches("NewPass456!", user.getPassword())).isTrue();
        assertThat(storedToken.isUsed()).isTrue();

        // Single-use check: second attempt with same token must fail
        assertThatThrownBy(() -> authService.resetPassword(new ResetPasswordRequestDTO(rawToken, "AnotherPass789!")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already been used");

        // Expired token check
        PasswordResetToken expiredToken = new PasswordResetToken(
                jwtService.hashToken("expired-raw"),
                user,
                LocalDateTime.now().minusMinutes(5)
        );
        when(passwordResetTokenRepository.findByTokenHash(jwtService.hashToken("expired-raw")))
                .thenReturn(Optional.of(expiredToken));
        assertThatThrownBy(() -> authService.resetPassword(new ResetPasswordRequestDTO("expired-raw", "NewPass456!")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("expired");
    }

    @Test
    void register_triggersConfirmationEmailAndSucceedsEvenWhenEmailSkipped() {
        EmailService emailService = mock(EmailService.class);
        AuthService authWithEmail = new AuthService(
                userRepository,
                passwordResetTokenRepository,
                revokedTokenRepository,
                passwordEncoder,
                jwtService,
                authenticationManager,
                passwordResetNotifier,
                emailService,
                15L
        );

        when(userRepository.existsByEmailIgnoreCase("prem@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(9L);
            return u;
        });
        when(emailService.sendRegistrationConfirmation("prem@example.com", "Prem Mishra", Role.CANDIDATE))
                .thenReturn(false);

        AuthResponseDTO response = authWithEmail.register(
                new RegisterRequestDTO("Prem Mishra", "prem@example.com", "StrongPass123!", Role.CANDIDATE)
        );

        assertThat(response.getUser().getEmail()).isEqualTo("prem@example.com");
        verify(emailService).sendRegistrationConfirmation("prem@example.com", "Prem Mishra", Role.CANDIDATE);
    }

    @Test
    void registerWithOtpAndLoginVerificationGate_enforcesEmailVerificationExceptAdmin() {
        EmailService emailService = mock(EmailService.class);
        EmailOtpService emailOtpService = mock(EmailOtpService.class);
        AuthService authWithOtp = new AuthService(
                userRepository,
                passwordResetTokenRepository,
                revokedTokenRepository,
                passwordEncoder,
                jwtService,
                authenticationManager,
                passwordResetNotifier,
                emailService,
                emailOtpService,
                15L
        );

        when(userRepository.existsByEmailIgnoreCase("prem@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(12L);
            return u;
        });

        AuthResponseDTO registered = authWithOtp.register(
                new RegisterRequestDTO("Prem Mishra", "prem@example.com", "StrongPass123!", Role.CANDIDATE)
        );
        assertThat(registered.getUser().isEmailVerified()).isFalse();
        verify(emailOtpService).issueRegistrationOtp(any(User.class));

        User unverifiedCandidate = new User("Prem Mishra", "prem@example.com", "hash", Role.CANDIDATE);
        unverifiedCandidate.setId(12L);
        unverifiedCandidate.setEmailVerified(false);
        when(userRepository.findByEmailIgnoreCase("prem@example.com")).thenReturn(Optional.of(unverifiedCandidate));

        assertThatThrownBy(() -> authWithOtp.login(new LoginRequestDTO("prem@example.com", "StrongPass123!")))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("not verified");

        // Existing ADMIN user logs in safely even if emailVerified flag is false
        User admin = new User("Admin", "admin@intellihire.com", "hash", Role.ADMIN);
        admin.setId(99L);
        admin.setEmailVerified(false);
        when(userRepository.findByEmailIgnoreCase("admin@intellihire.com")).thenReturn(Optional.of(admin));
        AuthResponseDTO adminLogin = authWithOtp.login(new LoginRequestDTO("admin@intellihire.com", "AdminPass123!"));
        assertThat(adminLogin.getAccessToken()).isNotBlank();

        VerifyEmailRequestDTO verifyReq = new VerifyEmailRequestDTO("prem@example.com", "123456");
        ResendOtpRequestDTO resendReq = new ResendOtpRequestDTO("prem@example.com");
        authWithOtp.verifyEmail(verifyReq);
        authWithOtp.resendOtp(resendReq);
        verify(emailOtpService).verifyEmail(verifyReq);
        verify(emailOtpService).resendOtp(resendReq);
    }

    @Test
    void resetPassword_rejectsDisabledAccount() {
        User disabledUser = new User("Prem Mishra", "prem@example.com", "oldHash", Role.CANDIDATE);
        disabledUser.setId(25L);
        disabledUser.setEnabled(false);

        String rawToken = "disabled-account-token";
        String hashedToken = jwtService.hashToken(rawToken);
        PasswordResetToken resetToken = new PasswordResetToken(hashedToken, disabledUser, LocalDateTime.now().plusMinutes(10));
        when(passwordResetTokenRepository.findByTokenHash(hashedToken)).thenReturn(Optional.of(resetToken));

        assertThatThrownBy(() -> authService.resetPassword(new ResetPasswordRequestDTO(rawToken, "NewPass123!")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("disabled");
        verify(userRepository, never()).save(any());
    }
}
