package com.codeorbit.github;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import java.util.Optional;

interface OAuthStateStore extends JpaRepository<GithubOAuthState, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<GithubOAuthState> findByStateHash(String stateHash);
}
