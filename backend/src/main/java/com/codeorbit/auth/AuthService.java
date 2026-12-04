package com.codeorbit.auth;

import com.codeorbit.user.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
@Transactional
public class AuthService {
    private final UserRepository users;
    private final UserService profiles;
    private final ResetRepository resets;
    private final BCryptPasswordEncoder encoder;
    private final JwtUtil jwt;
    private final TokenService tokens;
    private final String frontend;
    private final ResetDelivery resetDelivery;

    public AuthService(UserRepository users, UserService profiles, ResetRepository resets,
                       BCryptPasswordEncoder encoder, JwtUtil jwt, TokenService tokens,
                       @Value("${app.frontend-url}") String frontend, ResetDelivery resetDelivery) {
        this.users = users;
        this.profiles = profiles;
        this.resets = resets;
        this.encoder = encoder;
        this.jwt = jwt;
        this.tokens = tokens;
        this.frontend = frontend;
        this.resetDelivery = resetDelivery;
    }

    public record Session(String accessToken, String refreshToken, ProfileView user) {}
    public Session register(Requests.Register data) {
        if (!data.password().equals(data.confirmPassword()))
            throw new ResponseStatusException(BAD_REQUEST, "confirmPassword: passwords must match");
        return session(profiles.create(data, encode(data.password())));
    }

    public Session login(Requests.Login data) {
        User user = users.findByEmail(data.email().toLowerCase(Locale.ROOT))
                .filter(u -> encoder.matches(data.password(), u.getPasswordHash()))
                .orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED, "Incorrect email or password"));
        return session(profiles.profile(user.getId()));
    }

    public Session refresh(String token) {
        User user = tokens.authenticate(token, "refresh");
        return session(profiles.profile(user.getId()));
    }

    private Session session(UserProfile profile) {
        User user = profile.getUser();
        return new Session(jwt.issue(user, "access", Duration.ofHours(1)),
                jwt.issue(user, "refresh", Duration.ofDays(7)), ProfileView.from(profile));
    }

    public void forgot(String email) {
        users.findByEmail(email.toLowerCase(Locale.ROOT)).ifPresent(user -> {
            byte[] bytes = new byte[32];
            new SecureRandom().nextBytes(bytes);
            String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            PasswordResetToken token = new PasswordResetToken();
            token.setUser(user);
            token.setTokenHash(JwtUtil.hash(raw));
            token.setExpiresAt(Instant.now().plus(Duration.ofMinutes(30)));
            resets.save(token);
            resetDelivery.send(user.getEmail(), frontend + "/reset-password?token=" + raw);
        });
    }

    public void reset(Requests.Reset data) {
        String hash = JwtUtil.hash(data.token());
        long id = resets.ownerOf(hash).orElseThrow(AuthService::invalidLink);
        User user = users.lockById(id).orElseThrow(AuthService::invalidLink);
        resets.findByTokenHash(hash)
                .filter(t -> !t.isUsed() && t.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(AuthService::invalidLink);
        changeCredential(user, data.newPassword());
    }

    private static ResponseStatusException invalidLink() {
        return new ResponseStatusException(BAD_REQUEST, "Reset link is invalid or expired");
    }

    public void changePassword(long id, Requests.ChangePassword data) {
        User user = users.lockById(id).orElseThrow();
        if (!encoder.matches(data.currentPassword(), user.getPasswordHash()))
            throw new ResponseStatusException(BAD_REQUEST, "currentPassword: incorrect password");
        changeCredential(user, data.newPassword());
    }
    private void changeCredential(User user, String password) {
        user.setPasswordHash(encode(password));
        resets.invalidateFor(user.getId());
    }
    private String encode(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(BAD_REQUEST, "Password exceeds the 72-byte limit");
        return encoder.encode(password);
    }
}
