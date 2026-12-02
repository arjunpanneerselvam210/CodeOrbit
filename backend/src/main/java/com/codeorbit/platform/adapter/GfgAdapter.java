package com.codeorbit.platform.adapter;

import com.codeorbit.platform.Platform;

public class GfgAdapter implements PlatformAdapter {
    public PlatformStats fetchStats(String username) {
        return PlatformStats.unavailable(Platform.GFG.profileUrl(username));
    }
    public boolean verifyAccount(String username, String code) { return false; }
}
