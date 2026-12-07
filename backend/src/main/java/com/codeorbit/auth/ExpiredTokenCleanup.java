package com.codeorbit.auth;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ExpiredTokenCleanup {
    private final EntityManager db;
    public ExpiredTokenCleanup(EntityManager db) { this.db = db; }

    @Scheduled(cron="0 15 3 * * *", zone="UTC")
    @Transactional
    public void purgeExpired() {
        Instant now = Instant.now();
        for (String entity : new String[]{"PasswordResetToken", "GithubOAuthState", "RefreshToken", "EmailVerificationToken"}) {
            db.createQuery("delete from " + entity + " t where t.expiresAt < :now")
                    .setParameter("now", now).executeUpdate();
        }
    }
}
