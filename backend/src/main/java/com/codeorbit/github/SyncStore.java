package com.codeorbit.github;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Optional;

interface SyncStore extends JpaRepository<GithubSyncRecord, Long> {
    Optional<GithubSyncRecord> findBySubmissionId(long submissionId);
    Optional<GithubSyncRecord> findByIdAndSubmissionUserId(long id, long userId);
    java.util.List<GithubSyncRecord> findBySubmissionUserIdAndSubmissionIdIn(long userId, java.util.Collection<Long> ids);
    Page<GithubSyncRecord> findBySubmissionUserIdOrderByIdDesc(long userId, Pageable pageable);
}
