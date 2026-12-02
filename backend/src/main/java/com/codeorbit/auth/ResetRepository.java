package com.codeorbit.auth;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import java.util.Optional;

public interface ResetRepository extends JpaRepository<PasswordResetToken, Long> {
    @Query("select r.user.id from PasswordResetToken r where r.tokenHash = :hash")
    Optional<Long> ownerOf(String hash);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PasswordResetToken> findByTokenHash(String hash);
    @Modifying
    @Query("update PasswordResetToken r set r.used = true where r.user.id = :id and r.used = false")
    void invalidateFor(long id);
}
