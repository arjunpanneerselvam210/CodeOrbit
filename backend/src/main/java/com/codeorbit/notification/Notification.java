package com.codeorbit.notification;
import com.codeorbit.user.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;
@Entity @Getter @Setter @Table(name="notifications")
public class Notification {
 public enum Type { DAILY_REMINDER, STREAK_AT_RISK, GOAL_REMINDER, SYNC_FAILED, GENERAL }
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false,fetch=FetchType.LAZY) private User user;
 @Enumerated(EnumType.STRING) @Column(nullable=false) private Type type;
 @Column(nullable=false,length=2000) private String message;
 @Column(nullable=false) private boolean read=false;
 @Column(nullable=false) private Instant createdAt=Instant.now();
}
