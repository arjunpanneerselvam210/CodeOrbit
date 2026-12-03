package com.codeorbit.problem;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import com.codeorbit.platform.Platform;
import java.util.*;

@Entity
@Getter @Setter
@Table(name = "problems", uniqueConstraints = @UniqueConstraint(columnNames = {"platform", "platform_problem_id"}))
public class Problem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private Platform platform;
    @Column(nullable = false)
    private String platformProblemId;
    @Column(nullable = false)
    private String title;
    @Column(length = 2048, nullable = false)
    private String problemUrl;
    @Enumerated(EnumType.STRING)
    private Difficulty difficulty;
    @ManyToMany
    @JoinTable(name = "problem_topics", joinColumns = @JoinColumn(name = "problem_id"),
            inverseJoinColumns = @JoinColumn(name = "topic_id"))
    private Set<Topic> topics = new HashSet<>();
}
