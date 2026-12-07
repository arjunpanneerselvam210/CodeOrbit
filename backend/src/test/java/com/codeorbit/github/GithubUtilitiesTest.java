package com.codeorbit.github;

import com.codeorbit.platform.Platform;
import java.util.Base64;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class GithubUtilitiesTest {
    @Test void buildsPathsAndSuffixes() {
        var paths = new GithubPathBuilder();
        Instant time = Instant.parse("2026-09-09T14:39:30Z");
        assertThat(paths.solution(Platform.LEETCODE, "1", "Two: Sum", "Java", time, 1))
                .isEqualTo("Leetcode/0001-two-sum/0001-two-sum-09-09-2026-14-39-30.java");
        assertThat(paths.solution(Platform.CODEFORCES, "4A", "Watermelon", "C++", time, 2))
                .isEqualTo("Codeforces/4a-watermelon/4a-watermelon-09-09-2026-14-39-30 (2).cpp");
        assertThat(paths.solution(Platform.LEETCODE, "1", "Two Sum", "cpp", time, 1))
                .isEqualTo("Leetcode/0001-two-sum/0001-two-sum-09-09-2026-14-39-30.cpp");
        assertThat(paths.solution(Platform.GFG, "", "Reverse Array", "unknown", time, 3))
                .isEqualTo("GeeksForGeeks/reverse-array/reverse-array-09-09-2026-14-39-30 (3).txt");
        assertThat(paths.folder(Platform.LEETCODE,"two-sum","Two Sum")).isEqualTo("Leetcode/two-sum");
        assertThat(paths.folder(Platform.CODECHEF,"x","Two Sum")).isEqualTo("CodeChef/two-sum");
        assertThat(paths.folder(Platform.HACKERRANK,"x","Solve Me First")).isEqualTo("HackerRank/solve-me-first");
        assertThat(paths.solution(Platform.LEETCODE,"1","Two Sum","Java",time.plusSeconds(1),1))
                .isNotEqualTo(paths.solution(Platform.LEETCODE,"1","Two Sum","Java",time,1));
        assertThatThrownBy(() -> paths.folder(Platform.LEETCODE, "1", ".."))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test void encryptsAndDetectsTampering() {
        String key = Base64.getEncoder().encodeToString(new byte[32]);
        var encryption = new EncryptionUtil(key);
        String encrypted = encryption.encrypt("secret-token");
        assertThat(encryption.decrypt(encrypted)).isEqualTo("secret-token");
        assertThat(encryption.encrypt("secret-token")).isNotEqualTo(encrypted);
        byte[] tampered = Base64.getDecoder().decode(encrypted);
        tampered[tampered.length - 1] ^= 1;
        assertThatThrownBy(() -> encryption.decrypt(Base64.getEncoder().encodeToString(tampered)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
