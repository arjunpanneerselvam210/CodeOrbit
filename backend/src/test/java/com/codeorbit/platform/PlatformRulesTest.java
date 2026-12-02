package com.codeorbit.platform;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class PlatformRulesTest {
    @Test void cooldownRoundsUpAndExpiresAtFifteenMinutes() {
        var start = Instant.parse("2026-01-01T00:00:00Z");
        assertThat(PlatformService.remainingMinutes(null, start)).isZero();
        assertThat(PlatformService.remainingMinutes(start, start)).isEqualTo(15);
        assertThat(PlatformService.remainingMinutes(start, start.plusSeconds(900).minusNanos(1))).isOne();
        assertThat(PlatformService.remainingMinutes(start, start.plusSeconds(900))).isZero();
    }
    @Test void verificationCodesAreRandomAndSuitableForProfileText() {
        String code = PlatformService.newCode();
        assertThat(code).matches("codeorbit-[a-f0-9]{16}").isNotEqualTo(PlatformService.newCode());
    }
}
