package com.codeorbit.auth;
import com.codeorbit.user.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;
@Entity @Table(name="email_verification_tokens") @Getter @Setter
public class EmailVerificationToken {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false,fetch=FetchType.LAZY) private User user;
 @Column(nullable=false,unique=true) private String tokenHash;
 @Column(nullable=false) private String email;
 @Column(nullable=false) private Instant expiresAt;
 @Column(nullable=false) private boolean used;
}
