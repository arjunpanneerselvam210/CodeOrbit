package com.codeorbit.social;

import com.codeorbit.user.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="profile_privacy") @Getter @Setter
public class ProfilePrivacy {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @OneToOne(optional=false,fetch=FetchType.LAZY) @JoinColumn(name="user_id",nullable=false,unique=true) private User user;
 @Enumerated(EnumType.STRING) @Column(nullable=false) private ProfileAccessService.AccountType accountType=ProfileAccessService.AccountType.PUBLIC;
 @Column(nullable=false) private boolean searchable=true;
 @Enumerated(EnumType.STRING) @Column(nullable=false) private ProfileAccessService.Visibility location=ProfileAccessService.Visibility.ONLY_ME;
 @Enumerated(EnumType.STRING) @Column(nullable=false) private ProfileAccessService.Visibility socialLinks=ProfileAccessService.Visibility.EVERYONE;
 @Enumerated(EnumType.STRING) @Column(nullable=false) private ProfileAccessService.Visibility platformStats=ProfileAccessService.Visibility.EVERYONE;
 @Enumerated(EnumType.STRING) @Column(nullable=false) private ProfileAccessService.Visibility heatmap=ProfileAccessService.Visibility.EVERYONE;
 @Enumerated(EnumType.STRING) @Column(nullable=false) private ProfileAccessService.Visibility learningProgress=ProfileAccessService.Visibility.EVERYONE;
 @Enumerated(EnumType.STRING) @Column(nullable=false) private ProfileAccessService.Visibility topics=ProfileAccessService.Visibility.EVERYONE;
 @Enumerated(EnumType.STRING) @Column(nullable=false) private ProfileAccessService.Visibility githubSolutions=ProfileAccessService.Visibility.EVERYONE;
 @Column(nullable=false) private boolean showSubmissionHistory=true;
 @Enumerated(EnumType.STRING) @Column(nullable=false) private ProfileAccessService.Visibility followLists=ProfileAccessService.Visibility.EVERYONE;
}
