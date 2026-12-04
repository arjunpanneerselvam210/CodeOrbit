package com.codeorbit.analytics;
public final class TopicThresholds {
    public static final int STRONG = 20;
    public static final int MODERATE = 8;
    private TopicThresholds() {}
    public static String status(long count) {
        return count >= STRONG ? "Strong" : count >= MODERATE ? "Moderate" : count > 0 ? "Weak" : "Not practiced";
    }
}
