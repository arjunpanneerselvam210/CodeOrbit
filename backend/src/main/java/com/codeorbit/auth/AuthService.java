package com.codeorbit.auth;

import com.codeorbit.user.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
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
    private final PasswordResetRequests resetRequests;
    private final RefreshTokenRepository refreshTokens;
    private final EmailVerificationService verification;
    private final jakarta.persistence.EntityManager db;

    public AuthService(UserRepository users, UserService profiles, ResetRepository resets,
                       BCryptPasswordEncoder encoder, JwtUtil jwt, TokenService tokens, PasswordResetRequests resetRequests,
                       jakarta.persistence.EntityManager db, RefreshTokenRepository refreshTokens, EmailVerificationService verification) {
        this.users = users;
        this.profiles = profiles;
        this.resets = resets;
        this.encoder = encoder;
        this.jwt = jwt;
        this.tokens = tokens;
        this.resetRequests = resetRequests;
        this.db = db;
        this.refreshTokens = refreshTokens;
        this.verification = verification;
    }

    public record Session(String accessToken, String refreshToken, ProfileView user) {}
    public Session register(Requests.Register data) {
        if (!data.password().equals(data.confirmPassword()))
            throw new ResponseStatusException(BAD_REQUEST, "confirmPassword: passwords must match");
        var profile=profiles.create(data, encode(data.password()));
        verification.issue(profile.getUser().getId());
        return session(profile);
    }

    public Session login(Requests.Login data) {
        User user = users.findByEmail(data.email().toLowerCase(Locale.ROOT))
                .filter(u -> encoder.matches(data.password(), u.getPasswordHash()))
                .orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED, "Incorrect email or password"));
        return session(profiles.profile(user.getId()));
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public Session refresh(String token) {
        User authenticated = tokens.authenticate(token, "refresh");
        User user = users.lockById(authenticated.getId()).orElseThrow(AuthService::invalidSession);
        db.refresh(user);
        if (!JwtUtil.hash(user.getPasswordHash()).equals(jwt.parse(token,"refresh").get("credential"))) throw invalidSession();
        var row = refreshTokens.findByTokenHash(JwtUtil.hash(token)).orElseThrow(AuthService::invalidSession);
        if (!row.getUser().getId().equals(user.getId()) || !row.getExpiresAt().isAfter(Instant.now())) throw invalidSession();
        if (row.isRevoked()) {
            if (row.getReplacedBy() != null) refreshTokens.revokeFamily(row.getFamilyId());
            throw invalidSession();
        }
        Session next = session(profiles.profile(user.getId()), row.getFamilyId());
        row.setRevoked(true); row.setReplacedBy(JwtUtil.hash(next.refreshToken()));
        return next;
    }

    private Session session(UserProfile profile) {
        return session(profile, UUID.randomUUID().toString());
    }
    private Session session(UserProfile profile, String family) {
        User user = profile.getUser();
        String refresh=jwt.issue(user, "refresh", Duration.ofDays(7));
        var row=new RefreshToken(); row.setUser(user); row.setTokenHash(JwtUtil.hash(refresh));
        row.setFamilyId(family); row.setExpiresAt(jwt.parse(refresh,"refresh").getExpiration().toInstant());
        refreshTokens.save(row);
        return new Session(jwt.issue(user, "access", Duration.ofHours(1)), refresh, ProfileView.from(profile));
    }

    private static ResponseStatusException invalidSession() {
        return new ResponseStatusException(UNAUTHORIZED, "Session is invalid or expired");
    }
    public void logout(String token) {
        User authenticated = tokens.authenticate(token, "refresh");
        users.lockById(authenticated.getId()).orElseThrow(AuthService::invalidSession);
        var row=refreshTokens.findByTokenHash(JwtUtil.hash(token)).orElseThrow(AuthService::invalidSession);
        if (!row.getUser().getId().equals(authenticated.getId())) throw invalidSession();
        refreshTokens.revokeFamily(row.getFamilyId());
    }
    public void logoutEverywhere(long userId) {
        users.lockById(userId).orElseThrow(AuthService::invalidSession);
        refreshTokens.revokeUser(userId);
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public void forgot(String email) {
        try { resetRequests.send(email); }
        catch (org.springframework.core.task.TaskRejectedException e) {
            org.slf4j.LoggerFactory.getLogger(AuthService.class).warn("Password reset queue is full; request was not processed.");
        }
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
        refreshTokens.revokeUser(user.getId());
        db.createQuery("update GithubOAuthState s set s.used = true where s.user.id = :id and s.used = false")
                .setParameter("id", user.getId()).executeUpdate();
    }
    private String encode(String password) {
        if (Set.of("password123", "password1234", "1234567890", "12345678910", "qwerty12345", "letmein123", "admin12345")
                .contains(password.toLowerCase(Locale.ROOT)))
            throw new ResponseStatusException(BAD_REQUEST, "Choose a less common password");
        if (password.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(BAD_REQUEST, "Password exceeds the 72-byte limit");
        return encoder.encode(password);
    }
}
