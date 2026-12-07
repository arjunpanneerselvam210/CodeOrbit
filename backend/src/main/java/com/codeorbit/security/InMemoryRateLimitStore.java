package com.codeorbit.security;

import java.time.Clock;
import java.util.LinkedHashMap;
import org.springframework.stereotype.Component;

@Component
public class InMemoryRateLimitStore implements RateLimitStore {
    private record Window(long start, int count) {}
    private final LinkedHashMap<String, Window> windows = new LinkedHashMap<>();
    private final Clock clock;
    public InMemoryRateLimitStore() { this(Clock.systemUTC()); }
    InMemoryRateLimitStore(Clock clock) { this.clock = clock; }
    public synchronized long consume(String key, int limit, long seconds) {
        long now = clock.instant().getEpochSecond();
        Window current = windows.get(key);
        if (current == null || now >= current.start() + seconds || now < current.start()) {
            if (windows.size() >= 100_000) windows.entrySet().removeIf(entry -> now >= entry.getValue().start() + 3600);
            if (windows.size() >= 100_000 && !windows.containsKey(key)) return seconds;
            windows.put(key, new Window(now, 1));
            return 0;
        }
        if (current.count() >= limit) return Math.max(1, current.start() + seconds - now);
        windows.put(key, new Window(current.start(), current.count() + 1));
        return 0;
    }
}
