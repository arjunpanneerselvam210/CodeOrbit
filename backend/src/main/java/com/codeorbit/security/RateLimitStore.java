package com.codeorbit.security;

/** Returns seconds until the next request may be accepted, or zero if accepted. */
public interface RateLimitStore {
    long consume(String key, int limit, long windowSeconds);
}
