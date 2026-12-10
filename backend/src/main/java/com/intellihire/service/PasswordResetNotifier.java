package com.intellihire.service;

import java.time.LocalDateTime;

/**
 * Abstraction for delivering generated password reset tokens to users (e.g. via email).
 */
public interface PasswordResetNotifier {

    void sendResetToken(String email, String rawToken, LocalDateTime expiresAt);
}
