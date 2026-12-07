package com.codeorbit.github;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import java.util.Optional;

interface OAuthStateStore extends JpaRepository<GithubOAuthState, Long> {
    @Query("select s.user.id from GithubOAuthState s where s.stateHash = :hash")
    Optional<Long> ownerOf(String hash);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<GithubOAuthState> findByStateHash(String stateHash);
}
