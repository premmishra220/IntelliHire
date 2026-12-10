package com.intellihire.service;

import java.time.LocalDateTime;
import org.springframework.stereotype.Component;

/**
 * Email-backed {@link EmailOtpNotifier} delegating 6-digit OTP delivery to {@link EmailService}
 * without logging plain OTP values.
 */
@Component
public class SmtpEmailOtpNotifier implements EmailOtpNotifier {

    private final EmailService emailService;

    public SmtpEmailOtpNotifier(EmailService emailService) {
        this.emailService = emailService;
    }

    @Override
    public void sendOtp(String email, String fullName, String rawOtp, LocalDateTime expiresAt, long expirationMinutes) {
        emailService.sendEmailVerificationOtp(email, fullName, rawOtp, expiresAt, expirationMinutes);
    }
}
