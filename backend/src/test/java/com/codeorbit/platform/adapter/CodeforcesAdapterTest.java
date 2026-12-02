package com.codeorbit.platform.adapter;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class CodeforcesAdapterTest {
    @Test void countsDistinctProblemsAcrossAttemptsAndContests() throws Exception {
        try (var input = getClass().getResourceAsStream("/platform/codeforces-status.json")) {
            var rows = new ObjectMapper().readTree(input).get("result");
            var stats = CodeforcesAdapter.counts(rows, "https://codeforces.com/profile/test");
            assertThat(stats.attempted()).isEqualTo(3);
            assertThat(stats.total()).isEqualTo(2);
            assertThat(stats.easy()).isNull();
        }
    }
}
