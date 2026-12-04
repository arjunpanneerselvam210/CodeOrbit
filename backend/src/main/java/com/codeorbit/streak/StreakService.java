package com.codeorbit.streak;

import com.codeorbit.user.User;
import jakarta.persistence.EntityManager;
import java.time.*;
import java.util.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StreakService {
    private final EntityManager db;
    public StreakService(EntityManager db) { this.db = db; }
    public record Result(int currentStreak, int longestStreak, LocalDate lastActivityDate, int activeDays, boolean atRisk) {}
    public static Result calculate(Collection<LocalDate> activity, LocalDate today) {
        var days = new TreeSet<LocalDate>(activity);
        days.removeIf(day -> day.isAfter(today));
        int run = 0, longest = 0;
        LocalDate previous = null;
        for (LocalDate day : days) {
            run = previous != null && previous.plusDays(1).equals(day) ? run + 1 : 1;
            longest = Math.max(longest, run);
            previous = day;
        }
        LocalDate last = days.isEmpty() ? null : days.last();
        int current = last != null && !last.isBefore(today.minusDays(1)) ? run : 0;
        return new Result(current, longest, last, days.size(), current > 0 && !days.contains(today));
    }
    @Transactional
    public Result recalculate(long userId) {
        User user = db.find(User.class, userId, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        if (user == null) throw new IllegalArgumentException("User not found");
        var dates = db.createQuery("select distinct d.activityDate from DailyActivity d where d.user.id=:user and d.acceptedCount > 0", LocalDate.class)
                .setParameter("user", userId).getResultList();
        Result result = calculate(dates, LocalDate.now(ZoneId.of(user.getTimezone())));
        var rows = db.createQuery("from Streak s where s.user.id=:user", Streak.class).setParameter("user", userId).getResultList();
        Streak streak = rows.isEmpty() ? new Streak() : rows.get(0);
        streak.setUser(user); streak.setCurrentStreak(result.currentStreak());
        streak.setLongestStreak(result.longestStreak()); streak.setLastActivityDate(result.lastActivityDate());
        if (rows.isEmpty()) db.persist(streak);
        return result;
    }
    @Scheduled(cron = "0 0 0 * * *", zone = "UTC")
    @Transactional
    public void recalculateAll() {
        for (Long id : db.createQuery("select u.id from User u", Long.class).getResultList()) recalculate(id);
    }
}
