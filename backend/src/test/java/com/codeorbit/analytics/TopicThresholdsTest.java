package com.codeorbit.analytics;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
class TopicThresholdsTest {
    @Test void thresholds() {
        assertEquals("Not practiced",TopicThresholds.status(0));
        assertEquals("Weak",TopicThresholds.status(7));
        assertEquals("Moderate",TopicThresholds.status(8));
        assertEquals("Moderate",TopicThresholds.status(19));
        assertEquals("Strong",TopicThresholds.status(20));
    }
}
