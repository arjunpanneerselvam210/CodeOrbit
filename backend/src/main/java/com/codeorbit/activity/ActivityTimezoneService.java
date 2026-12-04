package com.codeorbit.activity;

import com.codeorbit.platform.Platform;
import com.codeorbit.streak.StreakService;
import com.codeorbit.submission.Submission;
import com.codeorbit.submission.Verdict;
import com.codeorbit.user.User;
import com.codeorbit.user.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActivityTimezoneService {
    private final EntityManager db;
    private final UserRepository users;
    private final StreakService streaks;
    public ActivityTimezoneService(EntityManager db, UserRepository users, StreakService streaks) {
        this.db = db; this.users = users; this.streaks = streaks;
    }
    private record Key(LocalDate day, Platform platform) {}

    @Transactional
    public User change(long userId, String timezone) {
        User user = users.lockById(userId).orElseThrow();
        ZoneId zone = ZoneId.of(timezone);
        var submissions = db.createQuery("from Submission s where s.user.id=:user", Submission.class)
                .setParameter("user", userId).getResultList();
        var buckets = new HashMap<Key, DailyActivity>();
        for (Submission submission : submissions) {
            Key key = new Key(submission.getSubmittedAt().atZone(zone).toLocalDate(), submission.getPlatform());
            DailyActivity activity = buckets.computeIfAbsent(key, k -> {
                var item = new DailyActivity(); item.setUser(user); item.setActivityDate(k.day()); item.setPlatform(k.platform()); return item;
            });
            if (submission.getStatus() == Verdict.ACCEPTED) activity.setAcceptedCount(activity.getAcceptedCount() + 1);
            else activity.setAttemptedCount(activity.getAttemptedCount() + 1);
        }
        db.createQuery("delete from DailyActivity d where d.user.id=:user").setParameter("user", userId).executeUpdate();
        user.setTimezone(timezone);
        buckets.values().forEach(db::persist);
        db.flush();
        streaks.recalculate(userId);
        return user;
    }
}
