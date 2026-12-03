package com.codeorbit.github;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter @Setter
@Table(name = "github_repositories")
public class GithubRepository {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.SET_NULL)
    private GithubAccount githubAccount;
    @Column(nullable = false)
    private String repositoryName;
    @Column(nullable = false)
    private String repositoryUrl;
    @Column(nullable = false)
    private String defaultBranch;
    @Column(nullable = false)
    private String ownerLogin;
    @Column(nullable = false)
    private boolean selected;
}
