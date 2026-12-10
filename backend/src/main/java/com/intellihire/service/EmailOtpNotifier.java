package com.intellihire.service;

import java.time.LocalDateTime;

/**
 * Abstraction for delivering generated email verification OTP codes to users.
 */
public interface EmailOtpNotifier {

    void sendOtp(String email, String fullName, String rawOtp, LocalDateTime expiresAt, long expirationMinutes);
}
