package com.codeorbit.notification;
import com.codeorbit.user.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;
@Entity @Getter @Setter @Table(name="push_subscriptions")
public class PushSubscription {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false,fetch=FetchType.LAZY) private User user;
 @Column(nullable=false,unique=true,length=2048) private String endpoint;
 @Column(nullable=false,length=1024) private String p256dh;
 @Column(nullable=false,length=1024) private String auth;
 @Column(nullable=false) private Instant createdAt=Instant.now();
}
