package com.codeorbit.platform;

public enum Platform {
    LEETCODE("https://leetcode.com/u/", "Put this code in the About me section of your public LeetCode profile."),
    GFG("https://www.geeksforgeeks.org/profile/", null),
    CODECHEF("https://www.codechef.com/users/", null),
    CODEFORCES("https://codeforces.com/profile/", "Put this code in the first name or organization field of your Codeforces profile."),
    HACKERRANK("https://www.hackerrank.com/profile/", null);

    private final String profileBase;
    private final String instruction;
    Platform(String profileBase, String instruction) {
        this.profileBase = profileBase;
        this.instruction = instruction;
    }
    public String profileUrl(String username) { return profileBase + username; }
    public boolean supportsImport() { return instruction != null; }
    public String instructions() {
        return instruction == null ? "Automatic verification is not available for this platform yet" : instruction;
    }
}
