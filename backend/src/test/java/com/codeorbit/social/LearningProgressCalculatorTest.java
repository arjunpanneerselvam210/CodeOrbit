package com.codeorbit.social;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static com.codeorbit.social.LearningProgressCalculator.*;
class LearningProgressCalculatorTest {
 private final ZoneId zone=ZoneId.of("Asia/Kolkata");
 private final Instant joined=Instant.parse("2026-01-01T00:00:00Z");
 private Solved solve(String time,String difficulty,String... topics){return new Solved(Instant.parse(time),difficulty,Set.of(topics));}
 @Test void excludesImportsFillsWeeksAndUsesLocalMonday() {
  var data=List.of(solve("2025-12-31T23:00:00Z","EASY","Arrays"),solve("2026-01-04T19:00:00Z","MEDIUM","Graphs"),solve("2026-01-19T05:00:00Z",null));
  var result=calculate(data,joined,zone,LocalDate.parse("2026-01-25"),"all");
  assertThat(result.startedAt()).isEqualTo(LocalDate.parse("2026-01-05"));
  assertThat(result.speed()).extracting(Week::newProblems).containsExactly(1L,0L,1L);
  assertThat(result.speed().get(2).cumulative()).isEqualTo(2);
  assertThat(result.unknownTopics()).isEqualTo(1);
  assertThat(result.topics()).extracting(TopicSeries::topic).containsExactly("Graphs");
  assertThat(result.difficultyMix().get(0).medium()).isEqualTo(1);
  assertThat(result.hasEnoughData()).isTrue();
 }
 @Test void trendAndInsufficientData() {
  var today=LocalDate.parse("2026-02-23"); var recent=List.of(solve("2026-02-23T06:00:00Z","EASY","Arrays"));
  assertThat(calculate(recent,joined,zone,today,"all").trend().direction()).isEqualTo("UP");
  assertThat(calculate(recent,joined,zone,today,"all").hasEnoughData()).isFalse();
  var old=List.of(solve("2026-01-19T06:00:00Z","EASY","Arrays"));
  assertThat(calculate(old,joined,zone,today,"all").trend().direction()).isEqualTo("DOWN");
  assertThat(calculate(List.of(),joined,zone,today,"all").trend().direction()).isEqualTo("STEADY");
  assertThatThrownBy(()->calculate(old,joined,zone,today,"bad")).isInstanceOf(IllegalArgumentException.class);
 }
}
