package com.codeorbit;

import com.codeorbit.auth.*;
import com.codeorbit.user.User;
import io.jsonwebtoken.*;
import java.time.Duration;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.assertj.core.api.Assertions.*;

class FoundationUnitTest {
    private final JwtUtil jwt = new JwtUtil("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");
    private User user() {
        User user = new User();
        user.setId(42L);
        user.setPasswordHash("example-hash");
        return user;
    }
    @Test void passwordHashMatchesOnlyCorrectPassword() {
        var encoder = new BCryptPasswordEncoder();
        String hash = encoder.encode("example-password");
        assertThat(hash).isNotEqualTo("example-password");
        assertThat(encoder.matches("example-password",hash)).isTrue();
        assertThat(encoder.matches("different",hash)).isFalse();
    }
    @Test void tokenHasExpectedIdentityAndPurpose() {
        String token = jwt.issue(user(), "access", Duration.ofHours(1));
        assertThat(jwt.parse(token,"access").getSubject()).isEqualTo("42");
        assertThatThrownBy(() -> jwt.parse(token,"refresh")).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> jwt.parse("broken","access")).isInstanceOf(JwtException.class);
    }
    @Test void expiredTokenRejected() {
        String token = jwt.issue(user(),"access",Duration.ofSeconds(-2));
        assertThatThrownBy(() -> jwt.parse(token,"access")).isInstanceOf(ExpiredJwtException.class);
    }
    @Test void usernameValidation() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            for (String invalid : new String[]{"ab","has spaces","averyverylongusername123"}) {
                assertThat(validator.validateValue(Requests.Register.class,"username",invalid)).isNotEmpty();
            }
            assertThat(validator.validateValue(Requests.Register.class,"username","Arjun_23")).isEmpty();
        }
    }
}
