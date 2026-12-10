package com.intellihire.service;

import java.time.LocalDateTime;
import org.springframework.stereotype.Component;

/**
 * Email-backed {@link PasswordResetNotifier} delegating password reset delivery
 * to {@link EmailService} without logging raw tokens.
 */
@Component
public class EmailPasswordResetNotifier implements PasswordResetNotifier {

    private final EmailService emailService;

    public EmailPasswordResetNotifier(EmailService emailService) {
        this.emailService = emailService;
    }

    @Override
    public void sendResetToken(String email, String rawToken, LocalDateTime expiresAt) {
        emailService.sendPasswordResetEmail(email, rawToken, expiresAt);
    }
}
