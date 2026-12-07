package com.codeorbit.platform;

import com.codeorbit.platform.adapter.*;
import com.codeorbit.user.UserRepository;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
@Transactional
public class PlatformService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final UserRepository users;
    private final PlatformRepository accounts;
    private final PlatformAdapterFactory adapters;

    public PlatformService(UserRepository users, PlatformRepository accounts, PlatformAdapterFactory adapters) {
        this.users = users;
        this.accounts = accounts;
        this.adapters = adapters;
    }

    @Transactional(readOnly = true)
    public List<AccountView> list(long user, int page, int size) {
        if (page < 0 || size < 1 || size > 100)
            throw new ResponseStatusException(BAD_REQUEST, "Use a nonnegative page and a size from 1 to 100.");
        return accounts.findByUserIdOrderById(user, PageRequest.of(page, size)).stream().map(AccountView::from).toList();
    }

    public AccountView connect(long user, Platform platform, String username) {
        var owner = users.lockById(user).orElseThrow();
        if (accounts.existsByUserIdAndPlatform(user, platform))
            throw new ResponseStatusException(CONFLICT, "You already connected an account for this platform.");
        PlatformAccount account = new PlatformAccount();
        account.setUser(owner);
        account.setPlatform(platform);
        account.setPlatformUsername(username);
        account.setVerificationCode(newCode());
        account.setProfileUrl(platform.profileUrl(username));
        importStats(account);
        return AccountView.from(accounts.save(account));
    }

    public AccountView verify(long user, long id) {
        PlatformAccount account = owned(user, id);
        Platform platform = account.getPlatform();
        boolean verified = adapters.forPlatform(platform).verifyAccount(account.getPlatformUsername(), platform.challenge(account.getVerificationCode()));
        account.setVerificationStatus(verified ? PlatformAccount.Verification.VERIFIED : PlatformAccount.Verification.NOT_VERIFIED);
        return AccountView.from(account);
    }

    public AccountView sync(long user, long id) {
        PlatformAccount account = owned(user, id);
        if (!account.getPlatform().supportsImport())
            throw new ResponseStatusException(BAD_REQUEST, "Automatic statistics import is unavailable for this platform.");
        checkCooldown(account);
        try {
            importStats(account);
        } catch (ResponseStatusException e) {
            account.setConnectionStatus(PlatformAccount.Connection.ERROR);
            account.setLastError(e.getReason());
        }
        return AccountView.from(account);
    }

    public String beginHistoryImport(long owner, long id) {
        PlatformAccount account = owned(owner, id);
        if (account.getPlatform() != Platform.CODEFORCES)
            throw new ResponseStatusException(BAD_REQUEST, "History import is available for Codeforces.");
        checkCooldown(account);
        account.setLastSyncAttemptAt(Instant.now());
        return account.getPlatformUsername();
    }

    public void authorizeBrowserHistory(long owner, long id, String username) {
        PlatformAccount account = owned(owner, id);
        if (account.getPlatform() != Platform.CODEFORCES || account.getVerificationStatus() != PlatformAccount.Verification.VERIFIED
                || !account.getPlatformUsername().equalsIgnoreCase(username))
            throw new ResponseStatusException(FORBIDDEN, "Connect and verify this Codeforces account before importing its history.");
    }

    private static void checkCooldown(PlatformAccount account) {
        long minutes = remainingMinutes(account.getLastSyncAttemptAt(), Instant.now());
        if (minutes > 0) throw new ResponseStatusException(TOO_MANY_REQUESTS,
                "Sync available in " + minutes + (minutes == 1 ? " minute." : " minutes."));
    }

    private void importStats(PlatformAccount account) {
        Platform platform = account.getPlatform();
        if (platform.supportsImport()) account.setLastSyncAttemptAt(Instant.now());
        PlatformStats stats = adapters.forPlatform(platform).fetchStats(account.getPlatformUsername());
        if (platform.supportsImport() && stats.total() == null && stats.easy() == null
                && stats.medium() == null && stats.hard() == null) {
            account.setConnectionStatus(PlatformAccount.Connection.ERROR);
            account.setLastError("The platform returned no recognizable statistics. Import is unavailable.");
            return;
        }
        account.apply(stats);
        if (platform.supportsImport()) account.setLastSyncedAt(Instant.now());
    }

    public void disconnect(long user, long id) { accounts.delete(owned(user, id)); }

    public List<HackerRankAdapter.BadgeProgress> hackerRankBadgeProgress(long user, long id) {
        PlatformAccount account = owned(user, id);
        if (account.getPlatform() != Platform.HACKERRANK)
            throw new ResponseStatusException(BAD_REQUEST, "Badge progress is available for HackerRank accounts.");
        return ((HackerRankAdapter) adapters.forPlatform(Platform.HACKERRANK)).badgeProgress(account.getPlatformUsername());
    }

    public HackerRankAdapter.ChallengeHistory hackerRankChallengeHistory(long user, long id) {
        PlatformAccount account = owned(user, id);
        if (account.getPlatform() != Platform.HACKERRANK)
            throw new ResponseStatusException(BAD_REQUEST, "Challenge history is available for HackerRank accounts.");
        return ((HackerRankAdapter) adapters.forPlatform(Platform.HACKERRANK)).challengeHistory(account.getPlatformUsername());
    }

    public AccountView updateCodeforcesProfileCount(long user, String username, int total) {
        PlatformAccount account = accounts.findByUserIdAndPlatform(user, Platform.CODEFORCES).orElseThrow(() ->
                new ResponseStatusException(NOT_FOUND, "Connect Codeforces first."));
        if (account.getVerificationStatus() != PlatformAccount.Verification.VERIFIED
                || !account.getPlatformUsername().equalsIgnoreCase(username))
            throw new ResponseStatusException(FORBIDDEN, "The Codeforces profile must match your verified account.");
        account.setProfileSolvedTotal(total);
        account.setProfileSolvedAt(Instant.now());
        return AccountView.from(account);
    }

    private PlatformAccount owned(long user, long id) {
        return accounts.findByIdAndUserId(id, user).orElseThrow(() ->
                new ResponseStatusException(NOT_FOUND, "Platform account was not found."));
    }

    static String newCode() {
        byte[] bytes = new byte[8];
        RANDOM.nextBytes(bytes);
        return "codeorbit-" + HexFormat.of().formatHex(bytes);
    }

    static long remainingMinutes(Instant lastAttempt, Instant now) {
        if (lastAttempt == null) return 0;
        Duration remaining = Duration.between(now, lastAttempt.plus(Duration.ofMinutes(15)));
        if (remaining.isNegative() || remaining.isZero()) return 0;
        return 1 + remaining.minusNanos(1).toMinutes();
    }
}
