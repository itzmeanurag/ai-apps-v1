package com.rag.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a user exceeds the configured rate limit.
 * Maps to HTTP 429 Too Many Requests.
 */
public class RateLimitExceededException extends BusinessException {

    public RateLimitExceededException(String message) {
        super(message, HttpStatus.TOO_MANY_REQUESTS);
    }

    public RateLimitExceededException() {
        this("Rate limit exceeded. Please slow down and try again.");
    }
}
