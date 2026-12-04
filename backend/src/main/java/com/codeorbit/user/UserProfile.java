package com.codeorbit.user;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@org.hibernate.annotations.DynamicUpdate
@Entity
@Table(name = "user_profiles")
@Getter @Setter
public class UserProfile {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @OneToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;
    @Column(length = 1000)
    private String bio;
    private String avatarUrl;
    private String githubUrl;
    private String linkedinUrl;
    @Column(length = 60) private String district;
    @Column(length = 60) private String state;
    @Column(length = 60) private String country;
    @Column(nullable = false)
    private boolean isPublic;
    @Column(nullable = false)
    private boolean showHeatmap = true;
    @Column(nullable = false)
    private boolean showStats = true;
    @Column(nullable = false)
    private boolean showSolutions = true;
}
