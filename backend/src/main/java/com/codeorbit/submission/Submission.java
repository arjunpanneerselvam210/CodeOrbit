package com.codeorbit.submission;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import com.codeorbit.user.User;
import com.codeorbit.problem.Problem;
import com.codeorbit.platform.*;
import java.time.Instant;

@Entity
@Getter @Setter
@Table(name = "submissions", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "platform", "external_submission_id"}))
public class Submission {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User user;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Problem problem;
    @ManyToOne(fetch = FetchType.LAZY)
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.SET_NULL)
    private PlatformAccount platformAccount;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private Platform platform;
    @Column(nullable = false)
    private String externalSubmissionId;
    @Column(nullable = false)
    private String language;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private Verdict status;
    @Column(columnDefinition = "text")
    private String sourceCode;
    private String codeHash;
    @Column(columnDefinition = "text")
    private String approachNote;
    @Column(nullable = false)
    private Instant submittedAt;
    @Column(nullable = false)
    private Instant createdAt;
}
