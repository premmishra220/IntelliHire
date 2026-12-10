package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intellihire.dto.MessageResponseDTO;
import com.intellihire.dto.ResendOtpRequestDTO;
import com.intellihire.dto.VerifyEmailRequestDTO;
import com.intellihire.entity.EmailOtpToken;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.exception.TooManyRequestsException;
import com.intellihire.repository.EmailOtpTokenRepository;
import com.intellihire.repository.UserRepository;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class EmailOtpServiceTest {

    private UserRepository userRepository;
    private EmailOtpTokenRepository otpTokenRepository;
    private JwtService jwtService;
    private EmailOtpNotifier otpNotifier;
    private EmailService emailService;
    private EmailOtpService otpService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        otpTokenRepository = mock(EmailOtpTokenRepository.class);
        byte[] keyBytes = new byte[32];
        new SecureRandom().nextBytes(keyBytes);
        jwtService = new JwtService(Base64.getEncoder().encodeToString(keyBytes), 3600_000L);
        otpNotifier = mock(EmailOtpNotifier.class);
        emailService = mock(EmailService.class);
        otpService = new EmailOtpService(
                userRepository,
                otpTokenRepository,
                jwtService,
                otpNotifier,
                emailService,
                5L,
                5,
                60L,
                5
        );
    }

    @Test
    void issueRegistrationOtp_storesSaltedHashNeverPlainOtpAndSkipsAdmin() {
        User candidate = new User("Prem Mishra", "prem@example.com", "hash", Role.CANDIDATE);
        candidate.setId(1L);
        candidate.setEmailVerified(false);
        when(otpTokenRepository.findByUserIdAndUsedFalse(1L)).thenReturn(List.of());

        otpService.issueRegistrationOtp(candidate);

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(otpNotifier).sendOtp(eq("prem@example.com"), eq("Prem Mishra"), otpCaptor.capture(), any(), eq(5L));
        String rawOtp = otpCaptor.getValue();
        assertThat(rawOtp).matches("^\\d{6}$");

        ArgumentCaptor<EmailOtpToken> tokenCaptor = ArgumentCaptor.forClass(EmailOtpToken.class);
        verify(otpTokenRepository).save(tokenCaptor.capture());
        EmailOtpToken stored = tokenCaptor.getValue();
        assertThat(stored.getOtpHash()).isNotEqualTo(rawOtp);
        assertThat(stored.getOtpHash()).isEqualTo(otpService.hashOtp("prem@example.com", rawOtp));
        assertThat(stored.isUsed()).isFalse();
        assertThat(stored.getExpiresAt()).isAfter(LocalDateTime.now().plusMinutes(4));

        // ADMIN account should never require registration OTP
        User admin = new User("Admin", "admin@intellihire.com", "hash", Role.ADMIN);
        admin.setId(2L);
        otpService.issueRegistrationOtp(admin);
        verify(otpNotifier, never()).sendOtp(eq("admin@intellihire.com"), any(), any(), any(), anyLong());
    }

    @Test
    void verifyEmail_validOtpVerifiesUserAndRejectsReuse() {
        User user = new User("Prem Mishra", "prem@example.com", "hash", Role.CANDIDATE);
        user.setId(1L);
        user.setEmailVerified(false);

        EmailOtpToken token = new EmailOtpToken(
                otpService.hashOtp("prem@example.com", "482910"),
                user,
                LocalDateTime.now().plusMinutes(5),
                LocalDateTime.now()
        );

        when(userRepository.findByEmailIgnoreCase("prem@example.com")).thenReturn(Optional.of(user));
        when(otpTokenRepository.findTopByUserIdOrderByCreatedAtDescIdDesc(1L)).thenReturn(Optional.of(token));

        MessageResponseDTO response = otpService.verifyEmail(new VerifyEmailRequestDTO("PREM@example.com", "482910"));
        assertThat(response.getMessage()).contains("verified");
        assertThat(user.isEmailVerified()).isTrue();
        assertThat(token.isUsed()).isTrue();
        verify(emailService).sendRegistrationConfirmation("prem@example.com", "Prem Mishra", Role.CANDIDATE);

        // Reusing the same OTP must be rejected
        assertThatThrownBy(() -> otpService.verifyEmail(new VerifyEmailRequestDTO("prem@example.com", "482910")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already been used");
    }

    @Test
    void verifyEmail_expiredOtpFailsAndMarksUsed() {
        User user = new User("Prem Mishra", "prem@example.com", "hash", Role.RECRUITER);
        user.setId(3L);
        user.setEmailVerified(false);

        EmailOtpToken expiredToken = new EmailOtpToken(
                otpService.hashOtp("prem@example.com", "123456"),
                user,
                LocalDateTime.now().minusMinutes(1),
                LocalDateTime.now().minusMinutes(6)
        );

        when(userRepository.findByEmailIgnoreCase("prem@example.com")).thenReturn(Optional.of(user));
        when(otpTokenRepository.findTopByUserIdOrderByCreatedAtDescIdDesc(3L)).thenReturn(Optional.of(expiredToken));

        assertThatThrownBy(() -> otpService.verifyEmail(new VerifyEmailRequestDTO("prem@example.com", "123456")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("expired");
        assertThat(expiredToken.isUsed()).isTrue();
        assertThat(user.isEmailVerified()).isFalse();
    }

    @Test
    void verifyEmail_locksOutAfterMaxFailedAttempts() {
        User user = new User("Prem Mishra", "prem@example.com", "hash", Role.CANDIDATE);
        user.setId(4L);
        user.setEmailVerified(false);

        EmailOtpToken token = new EmailOtpToken(
                otpService.hashOtp("prem@example.com", "999999"),
                user,
                LocalDateTime.now().plusMinutes(5),
                LocalDateTime.now()
        );

        when(userRepository.findByEmailIgnoreCase("prem@example.com")).thenReturn(Optional.of(user));
        when(otpTokenRepository.findTopByUserIdOrderByCreatedAtDescIdDesc(4L)).thenReturn(Optional.of(token));

        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> otpService.verifyEmail(new VerifyEmailRequestDTO("prem@example.com", "000000")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Invalid verification OTP");
        }
        assertThat(token.getFailedAttempts()).isEqualTo(4);
        assertThat(token.isUsed()).isFalse();

        assertThatThrownBy(() -> otpService.verifyEmail(new VerifyEmailRequestDTO("prem@example.com", "000000")))
                .isInstanceOf(TooManyRequestsException.class)
                .hasMessageContaining("Maximum OTP verification attempts exceeded");
        assertThat(token.getFailedAttempts()).isEqualTo(5);
        assertThat(token.isUsed()).isTrue();
    }

    @Test
    void resendOtp_enforcesCooldownAndHourlyCapAndInvalidatesPreviousOtp() {
        User user = new User("Prem Mishra", "prem@example.com", "hash", Role.CANDIDATE);
        user.setId(5L);
        user.setEmailVerified(false);

        EmailOtpToken recentToken = new EmailOtpToken(
                otpService.hashOtp("prem@example.com", "111111"),
                user,
                LocalDateTime.now().plusMinutes(4),
                LocalDateTime.now().minusSeconds(10)
        );
        when(userRepository.findByEmailIgnoreCase("prem@example.com")).thenReturn(Optional.of(user));
        when(otpTokenRepository.findTopByUserIdOrderByCreatedAtDescIdDesc(5L)).thenReturn(Optional.of(recentToken));

        // Cooldown violation
        assertThatThrownBy(() -> otpService.resendOtp(new ResendOtpRequestDTO("prem@example.com")))
                .isInstanceOf(TooManyRequestsException.class)
                .hasMessageContaining("wait");

        // Hourly limit violation
        EmailOtpToken olderToken = new EmailOtpToken(
                otpService.hashOtp("prem@example.com", "111111"),
                user,
                LocalDateTime.now().plusMinutes(1),
                LocalDateTime.now().minusMinutes(2)
        );
        when(otpTokenRepository.findTopByUserIdOrderByCreatedAtDescIdDesc(5L)).thenReturn(Optional.of(olderToken));
        when(otpTokenRepository.countByUserIdAndCreatedAtAfter(eq(5L), any())).thenReturn(5L);

        assertThatThrownBy(() -> otpService.resendOtp(new ResendOtpRequestDTO("prem@example.com")))
                .isInstanceOf(TooManyRequestsException.class)
                .hasMessageContaining("Too many OTP resend requests");

        // Allowed resend invalidates prior active token and issues fresh OTP
        when(otpTokenRepository.countByUserIdAndCreatedAtAfter(eq(5L), any())).thenReturn(1L);
        when(otpTokenRepository.findByUserIdAndUsedFalse(5L)).thenReturn(List.of(olderToken));

        MessageResponseDTO res = otpService.resendOtp(new ResendOtpRequestDTO("prem@example.com"));
        assertThat(res.getMessage()).contains("Verification OTP sent");
        assertThat(olderToken.isUsed()).isTrue();
        verify(otpNotifier).sendOtp(eq("prem@example.com"), eq("Prem Mishra"), any(), any(), eq(5L));
    }
}
