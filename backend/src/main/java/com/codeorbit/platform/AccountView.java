package com.codeorbit.platform;

import java.time.Instant;

public record AccountView(long id, Platform platform, String platformUsername, String profileUrl,
                          PlatformAccount.Verification verificationStatus, String verificationCode,
                          String instructions, PlatformAccount.Connection connectionStatus, String lastError,
                          Instant lastSyncedAt, Integer importedEasy, Integer importedMedium, Integer importedHard,
                          Integer importedTotal, Integer importedAttempted, Integer profileSolvedTotal, Instant profileSolvedAt, boolean showOnProfile) {
    static AccountView from(PlatformAccount a) {
        return new AccountView(a.getId(), a.getPlatform(), a.getPlatformUsername(), a.getProfileUrl(),
                a.getVerificationStatus(), a.getPlatform().challenge(a.getVerificationCode()), a.getPlatform().instructions(),
                a.getConnectionStatus(), a.getLastError(), a.getLastSyncedAt(), a.getImportedEasy(),
                a.getImportedMedium(), a.getImportedHard(), a.getImportedTotal(), a.getImportedAttempted(),
                a.getProfileSolvedTotal(), a.getProfileSolvedAt(), a.isShowOnProfile());
    }
}
