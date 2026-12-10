package com.intellihire.service;

import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Default {@link PasswordResetNotifier} implementation that records reset events without
 * exposing raw reset tokens in logs or HTTP responses.
 */
@Component
public class LoggingPasswordResetNotifier implements PasswordResetNotifier {

    private static final Logger log = LoggerFactory.getLogger(LoggingPasswordResetNotifier.class);

    @Override
    public void sendResetToken(String email, String rawToken, LocalDateTime expiresAt) {
        log.info(
                "Password reset token generated for '{}' (expires at {}). Configure an email/SMTP provider to deliver reset links.",
                email,
                expiresAt
        );
    }
}
