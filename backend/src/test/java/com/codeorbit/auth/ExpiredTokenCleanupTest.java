package com.codeorbit.auth;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ExpiredTokenCleanupTest {
    @Test void deletesOnlyExpiredTokens() {
        EntityManager db=mock(EntityManager.class); Query query=mock(Query.class);
        when(db.createQuery(anyString())).thenReturn(query);
        when(query.setParameter(eq("now"), any())).thenReturn(query);
        new ExpiredTokenCleanup(db).purgeExpired();
        verify(db).createQuery("delete from PasswordResetToken t where t.expiresAt < :now");
        verify(db).createQuery("delete from GithubOAuthState t where t.expiresAt < :now");
        verify(db).createQuery("delete from RefreshToken t where t.expiresAt < :now");
        verify(db).createQuery("delete from EmailVerificationToken t where t.expiresAt < :now");
        verify(query, times(4)).executeUpdate();
    }
}
