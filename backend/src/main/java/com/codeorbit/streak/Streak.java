package com.codeorbit.streak;

import com.codeorbit.user.User;
import jakarta.persistence.*;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Entity @Getter @Setter
@Table(name = "streaks", uniqueConstraints = @UniqueConstraint(columnNames = "user_id"))
public class Streak {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @OneToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id", nullable = false) private User user;
    @Column(nullable = false) private int currentStreak;
    @Column(nullable = false) private int longestStreak;
    private LocalDate lastActivityDate;
}
