package com.codeorbit.social;

import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;

/** Computes progress from first acceptance events, excluding anything before account creation. */
public final class LearningProgressCalculator {
    private LearningProgressCalculator() {}
    public record Solved(Instant at, String difficulty, Set<String> topics) {}
    public record Week(LocalDate weekStart, long newProblems, long cumulative) {}
    public record Trend(String direction, double recentAverage, double previousAverage) {}
    public record TopicPoint(LocalDate weekStart, long cumulative) {}
    public record TopicSeries(String topic, LocalDate firstPracticedAt, List<TopicPoint> weeks) {}
    public record Month(YearMonth month, long easy, long medium, long hard) {}
    public record Result(List<Week> speed, Trend trend, List<TopicSeries> topics, List<Month> difficultyMix,
                         LocalDate startedAt, boolean hasEnoughData, long unknownTopics) {}
    private static LocalDate week(LocalDate date) { return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)); }

    public static Result calculate(List<Solved> input, Instant joined, ZoneId zone, LocalDate today, String range) {
        int months = switch (range) { case "3m" -> 3; case "6m" -> 6; case "12m" -> 12; case "all" -> 0; default -> throw new IllegalArgumentException("Invalid range"); };
        List<Solved> solved = input.stream().filter(s -> !s.at().isBefore(joined) && !s.at().atZone(zone).toLocalDate().isAfter(today)).sorted(Comparator.comparing(Solved::at)).toList();
        LocalDate started = solved.isEmpty() ? null : solved.get(0).at().atZone(zone).toLocalDate();
        LocalDate start = week(months == 0 ? (started == null ? today : started) : today.minusMonths(months));
        LocalDate end = week(today);
        Map<LocalDate, Long> weekly = solved.stream().collect(Collectors.groupingBy(s -> week(s.at().atZone(zone).toLocalDate()), TreeMap::new, Collectors.counting()));
        long cumulative = weekly.entrySet().stream().filter(e -> e.getKey().isBefore(start)).mapToLong(Map.Entry::getValue).sum();
        List<Week> speed = new ArrayList<>();
        for (LocalDate w = start; !w.isAfter(end); w = w.plusWeeks(1)) { long count=weekly.getOrDefault(w,0L); cumulative+=count; speed.add(new Week(w,count,cumulative)); }
        double recent=average(weekly,end,0), previous=average(weekly,end,4);
        String direction=previous == 0 ? (recent == 0 ? "STEADY" : "UP") : recent > previous*1.1 ? "UP" : recent < previous*0.9 ? "DOWN" : "STEADY";
        Map<String,List<Solved>> topicGroups=new TreeMap<>(); long unknown=0;
        for (Solved s:solved) { if(s.topics()==null || s.topics().isEmpty()) unknown++; else for(String t:s.topics()) topicGroups.computeIfAbsent(t,k->new ArrayList<>()).add(s); }
        List<TopicSeries> series=new ArrayList<>();
        for(var entry:topicGroups.entrySet()) {
            var events=entry.getValue(); LocalDate first=events.get(0).at().atZone(zone).toLocalDate(); List<TopicPoint> points=new ArrayList<>();
            for(Week w:speed) { LocalDate next=w.weekStart().plusWeeks(1); points.add(new TopicPoint(w.weekStart(),events.stream().filter(s->s.at().atZone(zone).toLocalDate().isBefore(next)).count())); }
            series.add(new TopicSeries(entry.getKey(),first,points));
        }
        Map<YearMonth,long[]> mix=new TreeMap<>();
        for(Solved s:solved) { LocalDate d=s.at().atZone(zone).toLocalDate(); if(d.isBefore(start) || s.difficulty()==null) continue; int index=switch(s.difficulty()){case "EASY"->0;case "MEDIUM"->1;case "HARD"->2;default->-1;}; if(index>=0)mix.computeIfAbsent(YearMonth.from(d),k->new long[3])[index]++; }
        List<Month> difficulty=mix.entrySet().stream().map(e->new Month(e.getKey(),e.getValue()[0],e.getValue()[1],e.getValue()[2])).toList();
        boolean enough=weekly.size() >= 2;
        return new Result(List.copyOf(speed),new Trend(direction,recent,previous),List.copyOf(series),difficulty,started,enough,unknown);
    }
    private static double average(Map<LocalDate,Long> weekly,LocalDate end,int offset) { long count=0; for(int i=offset;i<offset+4;i++)count+=weekly.getOrDefault(end.minusWeeks(i),0L);return count/4.0; }
}
