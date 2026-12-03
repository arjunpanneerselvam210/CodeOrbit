package com.codeorbit.github;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

interface RepositoryStore extends JpaRepository<GithubRepository, Long> {
    List<GithubRepository> findByGithubAccountId(long accountId);
    Optional<GithubRepository> findByGithubAccountIdAndSelectedTrue(long accountId);
    Optional<GithubRepository> findByGithubAccountIdAndOwnerLoginAndRepositoryName(long accountId, String owner, String name);
}
