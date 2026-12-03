package com.codeorbit.submission;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class SubmissionRulesTest {
    @Test void hashesIgnoreTrailingWhitespaceAndPreserveIndentation() {
        assertThat(SubmissionService.hash("x \r\n  y\t\n")).isEqualTo(SubmissionService.hash("x\n  y"));
        assertThat(SubmissionService.hash("x\n  y")).isNotEqualTo(SubmissionService.hash("x\ny"));
    }
    @Test void activityUsesOwnerCalendarDay() {
        Instant when = Instant.parse("2025-01-01T23:30:00Z");
        assertThat(SubmissionService.activityDate(when,"Asia/Kolkata")).isEqualTo(LocalDate.parse("2025-01-02"));
        assertThat(SubmissionService.activityDate(when,"America/Los_Angeles")).isEqualTo(LocalDate.parse("2025-01-01"));
    }
    @Test void mapsCodeforcesMetadataWithoutInventingDifficulty() throws Exception {
        var row = new ObjectMapper().readTree("""
            {"id":12,"verdict":"TIME_LIMIT_EXCEEDED","programmingLanguage":"Java 17","creationTimeSeconds":123456,
             "problem":{"contestId":4,"index":"A","name":"Watermelon","rating":800,"tags":["dp","data structures"]}}
            """);
        var input = CodeforcesImport.map(row);
        assertThat(input.status()).isEqualTo(Verdict.TIME_LIMIT);
        assertThat(input.difficulty()).isNull();
        assertThat(input.topics()).containsExactly("Dynamic Programming");
        assertThat(input.sourceCode()).isNull();
        assertThat(input.platformProblemId()).isEqualTo("4A");
        assertThat(CodeforcesImport.verdict("UNKNOWN")).isEqualTo(Verdict.OTHER);
    }
}
