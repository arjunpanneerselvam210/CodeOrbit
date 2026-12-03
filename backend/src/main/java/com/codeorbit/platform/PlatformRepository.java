package com.codeorbit.platform;

import java.util.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;

public interface PlatformRepository extends JpaRepository<PlatformAccount,Long> {
    List<PlatformAccount> findByUserIdOrderById(long userId, Pageable page);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PlatformAccount> findByUserIdAndPlatform(long userId, Platform platform);
    boolean existsByUserIdAndPlatform(long userId, Platform platform);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PlatformAccount> findByIdAndUserId(long id, long userId);
}
