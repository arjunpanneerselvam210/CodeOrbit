package com.codeorbit.submission;

import com.codeorbit.platform.Platform;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class SubmissionUrlTest {
    private SubmissionInput input(Platform platform, String url) {
        return new SubmissionInput(platform, "id", "title", null, url, null, "Java", Verdict.ACCEPTED, "code", null, "event", null);
    }
    @Test void onlyAcceptsHttpsLinksFromTheMatchingPlatform() {
        assertThat(input(Platform.LEETCODE, "https://leetcode.com/problems/test").isValidProblemUrl()).isTrue();
        assertThat(input(Platform.CODEFORCES, "https://codeforces.com/problemset/problem/1/A").isValidProblemUrl()).isTrue();
        assertThat(input(Platform.CODECHEF, "https://www.codechef.com/problems/TEST").isValidProblemUrl()).isTrue();
        assertThat(input(Platform.GFG, "https://www.geeksforgeeks.org/problems/test").isValidProblemUrl()).isTrue();
        assertThat(input(Platform.HACKERRANK, "https://www.hackerrank.com/challenges/test/problem").isValidProblemUrl()).isTrue();
        assertThat(input(Platform.LEETCODE, "https://leetcode.com.evil.example/problems/test").isValidProblemUrl()).isFalse();
        assertThat(input(Platform.LEETCODE, "https://codeforces.com/problemset/problem/1/A").isValidProblemUrl()).isFalse();
        assertThat(input(Platform.LEETCODE, "http://leetcode.com/problems/test").isValidProblemUrl()).isFalse();
        assertThat(input(Platform.LEETCODE, "https://user@leetcode.com/problems/test").isValidProblemUrl()).isFalse();
        assertThat(input(Platform.LEETCODE, "https://leetcode.com:8443/problems/test").isValidProblemUrl()).isFalse();
    }
}
