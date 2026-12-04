package com.codeorbit.platform;

import com.codeorbit.user.User;
import com.codeorbit.platform.adapter.PlatformStats;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "platform_accounts", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "platform"}))
@Getter @Setter
public class PlatformAccount {
    public enum Verification { NOT_VERIFIED, VERIFIED }
    public enum Connection { CONNECTED, ERROR, DISCONNECTED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private Platform platform;
    @Column(nullable = false)
    private String platformUsername;
    @Column(nullable = false)
    private String profileUrl;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private Verification verificationStatus = Verification.NOT_VERIFIED;
    @Column(nullable = false)
    private String verificationCode;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private Connection connectionStatus = Connection.CONNECTED;
    private Instant lastSyncedAt;
    private Instant lastSyncAttemptAt;
    private String lastError;
    private Integer importedEasy;
    private Integer importedMedium;
    private Integer importedHard;
    private Integer importedTotal;
    private Integer importedAttempted;
    private Integer profileSolvedTotal;
    private Instant profileSolvedAt;
    @Column(nullable = false) private boolean showOnProfile = true;

    void apply(PlatformStats stats) {
        profileUrl = stats.profileUrl();
        importedEasy = stats.easy();
        importedMedium = stats.medium();
        importedHard = stats.hard();
        importedTotal = stats.total();
        importedAttempted = stats.attempted();
        connectionStatus = Connection.CONNECTED;
        lastError = null;
    }
}
