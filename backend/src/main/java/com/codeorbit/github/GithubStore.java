package com.codeorbit.github;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

interface GithubStore extends JpaRepository<GithubAccount, Long> {
    Optional<GithubAccount> findByUserId(long userId);
}
