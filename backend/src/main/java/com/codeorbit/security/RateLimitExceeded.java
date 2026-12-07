package com.codeorbit.security;

public class RateLimitExceeded extends RuntimeException {
    private final long retryAfter;
    public RateLimitExceeded(long retryAfter) { this.retryAfter = retryAfter; }
    public long retryAfter() { return retryAfter; }
}
