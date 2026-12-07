package com.codeorbit.auth;

import com.codeorbit.user.UserRepository;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PasswordResetRequests {
    private final UserRepository users;
    private final ResetRepository resets;
    private final ResetDelivery delivery;
    private final TransactionTemplate transactions;
    private final String frontend;
    private final SecureRandom random = new SecureRandom();

    public PasswordResetRequests(UserRepository users, ResetRepository resets, ResetDelivery delivery,
                                 TransactionTemplate transactions, @Value("${app.frontend-url}") String frontend) {
        this.users = users; this.resets = resets; this.delivery = delivery;
        this.transactions = transactions; this.frontend = frontend;
    }

    private record Message(String recipient, String link) {}

    @Async("resetEmailExecutor")
    public void send(String email) {
        Message message = transactions.execute(status -> users.findByEmail(email.toLowerCase(Locale.ROOT)).filter(user -> user.isEmailVerified()).map(user -> {
            byte[] bytes = new byte[32]; random.nextBytes(bytes);
            String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            var token = new PasswordResetToken();
            token.setUser(user); token.setTokenHash(JwtUtil.hash(raw));
            token.setExpiresAt(Instant.now().plus(Duration.ofMinutes(30))); resets.save(token);
            return new Message(user.getEmail(), frontend + "/reset-password?token=" + raw);
        }).orElse(null));
        if (message != null) delivery.send(message.recipient(), message.link());
    }
}
