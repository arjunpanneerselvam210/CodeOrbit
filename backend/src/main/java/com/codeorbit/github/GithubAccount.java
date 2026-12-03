package com.codeorbit.github;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import com.codeorbit.user.User;
import java.time.Instant;
@Entity
@Getter @Setter
@Table(name = "github_accounts")
public class GithubAccount {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @OneToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "user_id", unique = true, nullable = false)
    private User user;
    @Column(nullable = false)
    private String githubUsername;
    @Column(nullable = false, columnDefinition = "text")
    private String encryptedAccessToken;
    @Column(nullable = false)
    private boolean autoSync = true;
    @Column(nullable = false)
    private Instant connectedAt;
}
