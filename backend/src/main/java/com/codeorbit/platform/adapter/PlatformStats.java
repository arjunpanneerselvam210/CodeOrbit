package com.codeorbit.platform.adapter;

public record PlatformStats(Integer easy, Integer medium, Integer hard, Integer total, Integer attempted, String profileUrl) {
    public static PlatformStats unavailable(String url) {
        return new PlatformStats(null, null, null, null, null, url);
    }
}
