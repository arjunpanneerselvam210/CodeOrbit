package com.codeorbit.auth;

import com.codeorbit.user.User;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import javax.crypto.SecretKey;
import java.time.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JwtUtil {
    private final SecretKey key;
    public JwtUtil(@Value("${app.jwt-secret}") String secret) {
        key = Keys.hmacShaKeyFor(Base64.getDecoder().decode(secret));
    }

    public String issue(User user, String purpose, Duration lifetime) {
        Instant now = Instant.now();
        return Jwts.builder().id(UUID.randomUUID().toString()).subject(user.getId().toString()).claim("purpose", purpose)
                .claim("credential", hash(user.getPasswordHash())).issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(lifetime))).signWith(key).compact();
    }

    public Claims parse(String token, String purpose) {
        return Jwts.parser().verifyWith(key).require("purpose", purpose).build()
                .parseSignedClaims(token).getPayload();
    }

    public static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
