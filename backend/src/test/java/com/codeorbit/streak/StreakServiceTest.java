package com.codeorbit.streak;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class StreakServiceTest {
    private final LocalDate today = LocalDate.of(2026, 12, 3);
    @Test void emptyAndBrokenHistory() {
        assertEquals(0, StreakService.calculate(List.of(), today).currentStreak());
        var broken = StreakService.calculate(List.of(today.minusDays(5), today.minusDays(4)), today);
        assertEquals(0, broken.currentStreak()); assertEquals(2, broken.longestStreak());
    }
    @Test void todayAndYesterday() {
        var atRisk = StreakService.calculate(List.of(today.minusDays(2), today.minusDays(1)), today);
        assertEquals(2, atRisk.currentStreak()); assertTrue(atRisk.atRisk());
        var active = StreakService.calculate(List.of(today.minusDays(1), today, today), today);
        assertEquals(2, active.currentStreak()); assertFalse(active.atRisk()); assertEquals(2, active.activeDays());
    }
    @Test void longestCanBeEarlier() {
        var r = StreakService.calculate(List.of(today.minusDays(8),today.minusDays(7),today.minusDays(6),today), today);
        assertEquals(1,r.currentStreak()); assertEquals(3,r.longestStreak());
    }
    @Test void localMidnightDeterminesToday() {
        var instant=java.time.Instant.parse("2026-12-02T20:00:00Z");
        var india=instant.atZone(java.time.ZoneId.of("Asia/Kolkata")).toLocalDate();
        var utc=instant.atZone(java.time.ZoneOffset.UTC).toLocalDate();
        assertEquals(LocalDate.of(2026,12,3),india);
        assertTrue(StreakService.calculate(List.of(utc),india).atRisk());
        assertFalse(StreakService.calculate(List.of(utc),utc).atRisk());
    }

}
