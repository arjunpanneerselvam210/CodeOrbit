package com.codeorbit.auth;

import com.codeorbit.user.*;
import io.jsonwebtoken.*;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@Service
public class TokenService {
    private final JwtUtil jwt;
    private final UserRepository users;
    public TokenService(JwtUtil jwt, UserRepository users) { this.jwt = jwt; this.users = users; }

    public User authenticate(String token, String purpose) {
        try {
            Claims claims = jwt.parse(token, purpose);
            return users.findById(Long.valueOf(claims.getSubject()))
                    .filter(u -> JwtUtil.hash(u.getPasswordHash()).equals(claims.get("credential")))
                    .orElseThrow(TokenService::unauthorized);
        } catch (JwtException | IllegalArgumentException e) {
            throw unauthorized();
        }
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(UNAUTHORIZED, "Session is invalid or expired");
    }
}
