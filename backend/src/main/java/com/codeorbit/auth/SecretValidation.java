package com.codeorbit.auth;

import java.util.Base64;
import java.util.Arrays;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class SecretValidation {
    public SecretValidation(Environment environment) {
        boolean dev = Arrays.asList(environment.getActiveProfiles()).contains("dev");
        boolean prod = Arrays.asList(environment.getActiveProfiles()).contains("prod");
        if (prod && "log".equalsIgnoreCase(environment.getProperty("app.reset-delivery", "log")))
            throw new IllegalStateException("RESET_DELIVERY must not be log in the prod profile");
        if (dev && !prod) return;
        byte[] jwt = decode(environment.getProperty("app.jwt-secret"), "JWT_SECRET");
        if (jwt.length < 32 || allZero(jwt))
            throw new IllegalStateException("JWT_SECRET must be a non-test base64 key of at least 32 bytes");
        byte[] github = decode(environment.getProperty("app.github-encryption-key"), "GITHUB_ENCRYPTION_KEY");
        if (github.length != 32)
            throw new IllegalStateException("GITHUB_ENCRYPTION_KEY must be a base64 key of exactly 32 bytes");
    }

    private static byte[] decode(String value, String name) {
        try { return Base64.getDecoder().decode(value == null ? "" : value); }
        catch (IllegalArgumentException e) { throw new IllegalStateException(name + " must be valid base64", e); }
    }

    private static boolean allZero(byte[] bytes) {
        for (byte value : bytes) if (value != 0) return false;
        return true;
    }
}
