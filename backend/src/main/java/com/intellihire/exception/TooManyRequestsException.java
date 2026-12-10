package com.intellihire.exception;

/**
 * Exception thrown when an endpoint rate limit, resend cooldown, or maximum attempt quota is exceeded.
 */
public class TooManyRequestsException extends RuntimeException {

    public TooManyRequestsException(String message) {
        super(message);
    }
}
