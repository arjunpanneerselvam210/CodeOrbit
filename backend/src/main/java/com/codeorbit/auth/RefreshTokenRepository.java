package com.codeorbit.auth;

import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import jakarta.persistence.LockModeType;

interface RefreshTokenRepository extends JpaRepository<RefreshToken,Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshToken> findByTokenHash(String tokenHash);
    @Modifying @Query("update RefreshToken t set t.revoked=true where t.familyId=:family")
    void revokeFamily(String family);
    @Modifying @Query("update RefreshToken t set t.revoked=true where t.user.id=:userId")
    void revokeUser(long userId);
}
