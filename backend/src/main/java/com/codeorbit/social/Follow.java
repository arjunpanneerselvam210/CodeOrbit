package com.codeorbit.social;
import com.codeorbit.user.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;
@Entity @Table(name="follows",uniqueConstraints=@UniqueConstraint(columnNames={"follower_id","following_id"}),indexes={@Index(columnList="follower_id"),@Index(columnList="following_id")}) @Getter @Setter
public class Follow {
 public enum Status { PENDING, ACCEPTED }
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false,fetch=FetchType.LAZY) @JoinColumn(name="follower_id",nullable=false) private User follower;
 @ManyToOne(optional=false,fetch=FetchType.LAZY) @JoinColumn(name="following_id",nullable=false) private User following;
 @Enumerated(EnumType.STRING) @Column(nullable=false) private Status status;
 @Column(nullable=false,updatable=false) private Instant createdAt=Instant.now();
}
