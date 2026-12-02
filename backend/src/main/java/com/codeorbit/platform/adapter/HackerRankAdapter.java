package com.codeorbit.platform.adapter;

import com.codeorbit.platform.Platform;

public class HackerRankAdapter implements PlatformAdapter {
    public PlatformStats fetchStats(String username) {
        return PlatformStats.unavailable(Platform.HACKERRANK.profileUrl(username));
    }
    public boolean verifyAccount(String username, String code) { return false; }
}
