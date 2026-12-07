package com.codeorbit.github;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import com.codeorbit.user.User;
import java.time.Instant;
@Entity
@Getter @Setter
@Table(name = "github_oauth_states")
public class GithubOAuthState {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    private User user;
    @Column(nullable = false, unique = true)
    private String stateHash;
    @Column(nullable = false)
    private Instant expiresAt;
    @Column(nullable = false)
    private boolean used;
    @Column(nullable = false)
    private boolean privateRepositories;
}
