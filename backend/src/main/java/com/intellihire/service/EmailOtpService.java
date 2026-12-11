package com.intellihire.service;

import com.intellihire.dto.MessageResponseDTO;
import com.intellihire.dto.ResendOtpRequestDTO;
import com.intellihire.dto.VerifyEmailRequestDTO;
import com.intellihire.entity.AuditAction;
import com.intellihire.entity.EmailOtpToken;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.exception.TooManyRequestsException;
import com.intellihire.repository.EmailOtpTokenRepository;
import com.intellihire.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service managing 6-digit email OTP generation, SHA-256 salted hashing, expiration,
 * verification attempt limits, and resend frequency throttling.
 */
@Service
public class EmailOtpService {

    private static final int OTP_BOUND = 1_000_000;

    private final UserRepository userRepository;
    private final EmailOtpTokenRepository emailOtpTokenRepository;
    private final JwtService jwtService;
    private final EmailOtpNotifier emailOtpNotifier;
    private final EmailService emailService;
    private final AuditService auditService;
    private final long otpExpirationMinutes;
    private final int maxVerificationAttempts;
    private final long resendCooldownSeconds;
    private final int maxResendsPerHour;
    private final SecureRandom secureRandom = new SecureRandom();

    public EmailOtpService(
            UserRepository userRepository,
            EmailOtpTokenRepository emailOtpTokenRepository,
            JwtService jwtService,
            EmailOtpNotifier emailOtpNotifier,
            EmailService emailService,
            long otpExpirationMinutes,
            int maxVerificationAttempts,
            long resendCooldownSeconds,
            int maxResendsPerHour
    ) {
        this(
                userRepository,
                emailOtpTokenRepository,
                jwtService,
                emailOtpNotifier,
                emailService,
                null,
                otpExpirationMinutes,
                maxVerificationAttempts,
                resendCooldownSeconds,
                maxResendsPerHour
        );
    }

    @Autowired
    public EmailOtpService(
            UserRepository userRepository,
            EmailOtpTokenRepository emailOtpTokenRepository,
            JwtService jwtService,
            EmailOtpNotifier emailOtpNotifier,
            EmailService emailService,
            AuditService auditService,
            @Value("${intellihire.security.otp.expiration-minutes:5}") long otpExpirationMinutes,
            @Value("${intellihire.security.otp.max-attempts:5}") int maxVerificationAttempts,
            @Value("${intellihire.security.otp.resend-cooldown-seconds:60}") long resendCooldownSeconds,
            @Value("${intellihire.security.otp.max-resends-per-hour:5}") int maxResendsPerHour
    ) {
        this.userRepository = userRepository;
        this.emailOtpTokenRepository = emailOtpTokenRepository;
        this.jwtService = jwtService;
        this.emailOtpNotifier = emailOtpNotifier;
        this.emailService = emailService;
        this.auditService = auditService;
        this.otpExpirationMinutes = otpExpirationMinutes;
        this.maxVerificationAttempts = maxVerificationAttempts;
        this.resendCooldownSeconds = resendCooldownSeconds;
        this.maxResendsPerHour = maxResendsPerHour;
    }

    /**
     * Generates and dispatches a fresh 6-digit verification OTP for a newly registered user.
     */
    @Transactional
    public void issueRegistrationOtp(User user) {
        if (user == null || user.getRole() == Role.ADMIN || user.isEmailVerified()) {
            return;
        }
        createAndDispatchOtp(user);
    }

    /**
     * Verifies a user's email address using an active, unexpired 6-digit OTP while enforcing
     * single-use semantics and maximum failed verification attempts.
     */
    @Transactional(noRollbackFor = {IllegalArgumentException.class, TooManyRequestsException.class})
    public MessageResponseDTO verifyEmail(VerifyEmailRequestDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("Email verification request must not be null");
        }
        String email = normalizeEmail(request.getEmail());
        String otp = requireSixDigitOtp(request.getOtp());

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new IllegalArgumentException("Invalid email or verification OTP"));

        EmailOtpToken token = emailOtpTokenRepository.findTopByUserIdOrderByCreatedAtDescIdDesc(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("Invalid email or verification OTP"));

        if (token.isUsed()) {
            throw new IllegalArgumentException("Verification OTP has already been used");
        }

        LocalDateTime now = LocalDateTime.now();
        if (token.getExpiresAt().isBefore(now)) {
            token.setUsed(true);
            emailOtpTokenRepository.save(token);
            throw new IllegalArgumentException("Verification OTP has expired");
        }

        if (token.getFailedAttempts() >= maxVerificationAttempts) {
            token.setUsed(true);
            emailOtpTokenRepository.save(token);
            throw new TooManyRequestsException("Maximum OTP verification attempts exceeded. Please request a new OTP.");
        }

        String candidateHash = hashOtp(user.getEmail(), otp);
        boolean matches = MessageDigest.isEqual(
                candidateHash.getBytes(StandardCharsets.UTF_8),
                token.getOtpHash().getBytes(StandardCharsets.UTF_8)
        );
        if (!matches) {
            int updatedAttempts = token.getFailedAttempts() + 1;
            token.setFailedAttempts(updatedAttempts);
            if (updatedAttempts >= maxVerificationAttempts) {
                token.setUsed(true);
                emailOtpTokenRepository.save(token);
                throw new TooManyRequestsException("Maximum OTP verification attempts exceeded. Please request a new OTP.");
            }
            emailOtpTokenRepository.save(token);
            throw new IllegalArgumentException("Invalid verification OTP");
        }

        token.setUsed(true);
        emailOtpTokenRepository.save(token);

        user.setEmailVerified(true);
        userRepository.save(user);

        if (auditService != null) {
            auditService.recordForUser(
                    user,
                    AuditAction.EMAIL_VERIFIED,
                    "User",
                    user.getId(),
                    "Verified email address via 6-digit OTP"
            );
        }

        if (emailService != null) {
            emailService.sendRegistrationConfirmation(user.getEmail(), user.getFullName(), user.getRole());
        }

        return new MessageResponseDTO("Email verified successfully");
    }

    /**
     * Resends a fresh 6-digit OTP to an unverified user while enforcing cooldown and hourly frequency limits.
     */
    @Transactional
    public MessageResponseDTO resendOtp(ResendOtpRequestDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("Resend OTP request must not be null");
        }
        String email = normalizeEmail(request.getEmail());
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new EntityNotFoundException("User not found with email: " + email));

        if (!user.isEnabled()) {
            throw new IllegalArgumentException("User account is disabled");
        }
        if (user.getRole() == Role.ADMIN || user.isEmailVerified()) {
            throw new IllegalArgumentException("Email address is already verified");
        }

        LocalDateTime now = LocalDateTime.now();
        emailOtpTokenRepository.findTopByUserIdOrderByCreatedAtDescIdDesc(user.getId())
                .ifPresent(latest -> {
                    if (latest.getLastSentAt() != null
                            && latest.getLastSentAt().plusSeconds(resendCooldownSeconds).isAfter(now)) {
                        throw new TooManyRequestsException(
                                "Please wait before requesting another verification OTP"
                        );
                    }
                });

        long sentInLastHour = emailOtpTokenRepository.countByUserIdAndCreatedAtAfter(
                user.getId(),
                now.minusHours(1)
        );
        if (sentInLastHour >= maxResendsPerHour) {
            throw new TooManyRequestsException("Too many OTP resend requests. Please try again later.");
        }

        createAndDispatchOtp(user);
        return new MessageResponseDTO("Verification OTP sent to your email address");
    }

    private void createAndDispatchOtp(User user) {
        List<EmailOtpToken> activeTokens = emailOtpTokenRepository.findByUserIdAndUsedFalse(user.getId());
        if (!activeTokens.isEmpty()) {
            for (EmailOtpToken existing : activeTokens) {
                existing.setUsed(true);
            }
            emailOtpTokenRepository.saveAll(activeTokens);
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expiresAt = now.plusMinutes(otpExpirationMinutes);
        String rawOtp = generateSixDigitOtp();
        String otpHash = hashOtp(user.getEmail(), rawOtp);

        EmailOtpToken token = new EmailOtpToken(otpHash, user, expiresAt, now);
        emailOtpTokenRepository.save(token);

        emailOtpNotifier.sendOtp(user.getEmail(), user.getFullName(), rawOtp, expiresAt, otpExpirationMinutes);
    }

    public String hashOtp(String email, String rawOtp) {
        return jwtService.hashToken(normalizeEmail(email) + ":" + requireSixDigitOtp(rawOtp));
    }

    private String generateSixDigitOtp() {
        int value = secureRandom.nextInt(OTP_BOUND);
        return String.format(Locale.ROOT, "%06d", value);
    }

    private String normalizeEmail(String email) {
        if (email == null || email.trim().isEmpty()) {
            throw new IllegalArgumentException("Email must not be null or blank");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String requireSixDigitOtp(String otp) {
        if (otp == null || !otp.trim().matches("^\\d{6}$")) {
            throw new IllegalArgumentException("OTP must be a 6-digit numeric code");
        }
        return otp.trim();
    }
}
