package com.codeorbit.activity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import com.codeorbit.platform.Platform;
import com.codeorbit.user.User;
import java.time.LocalDate;

@Entity
@Getter @Setter
@Table(name = "daily_activities", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "activity_date", "platform"}))
public class DailyActivity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User user;
    @Column(nullable = false)
    private LocalDate activityDate;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private Platform platform;
    @Column(nullable = false)
    private int acceptedCount;
    @Column(nullable = false)
    private int attemptedCount;
}
