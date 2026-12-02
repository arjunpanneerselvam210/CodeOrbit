package com.codeorbit.platform.adapter;

public interface PlatformAdapter {
    PlatformStats fetchStats(String username);
    boolean verifyAccount(String username, String code);
}
