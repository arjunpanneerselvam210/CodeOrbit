package com.codeorbit.github;

import com.codeorbit.platform.Platform;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class GithubUtilitiesTest {
    @Test void buildsPathsAndSuffixes() {
        var paths = new GithubPathBuilder();
        assertThat(paths.solution(Platform.LEETCODE, "1", "Two: Sum", "Java", 1))
                .isEqualTo("Leetcode/1. Two Sum/Two Sum.java");
        assertThat(paths.solution(Platform.CODEFORCES, "4A", "Watermelon", "C++", 2))
                .isEqualTo("Codeforces/4A. Watermelon/Watermelon (2).cpp");
        assertThat(paths.solution(Platform.GFG, "", "Reverse Array", "unknown", 3))
                .isEqualTo("GeeksForGeeks/Reverse Array/Reverse Array (3).txt");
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
