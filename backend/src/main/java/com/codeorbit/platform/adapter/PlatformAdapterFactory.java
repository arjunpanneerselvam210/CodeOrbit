package com.codeorbit.platform.adapter;

import com.codeorbit.platform.Platform;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import java.time.Duration;

@Component
public class PlatformAdapterFactory {

    private final RestTemplate http;
    public PlatformAdapterFactory(RestTemplate http) { this.http = http; }
    @Bean static RestTemplate platformHttp(RestTemplateBuilder builder) {
        return builder.connectTimeout(Duration.ofSeconds(5)).readTimeout(Duration.ofSeconds(10)).build();
    }

    public CodeforcesAdapter codeforces() { return new CodeforcesAdapter(http); }

    public PlatformAdapter forPlatform(Platform platform) {
        return switch (platform) {
            case CODEFORCES -> codeforces();
            case LEETCODE -> new LeetCodeAdapter(http);
            case GFG -> new GfgAdapter(http);
            case HACKERRANK -> new HackerRankAdapter(http);
            case CODECHEF -> new CodeChefAdapter(http);
        };
    }
}
