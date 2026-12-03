package com.codeorbit.github;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import com.codeorbit.submission.Submission;
import java.time.Instant;
@Entity
@Getter @Setter
@Table(name = "github_sync_records")
public class GithubSyncRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    public enum Status { PENDING, SYNCED, FAILED, SKIPPED, CONFLICT }
    @OneToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "submission_id", unique = true)
    private Submission submission;
    @ManyToOne(fetch = FetchType.LAZY)
    private GithubRepository repository;
    @Column(length = 2048)
    private String filePath;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private Status syncStatus = Status.PENDING;
    private String commitSha;
    @Column(length = 2048)
    private String commitUrl;
    @Column(nullable = false)
    private int retryCount;
    @Column(length = 2000)
    private String lastError;
    private Instant syncedAt;
    private boolean solutionWritten;
    private String conflictAction;
}
