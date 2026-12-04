package com.codeorbit.platform;

public enum Platform {
    LEETCODE("https://leetcode.com/u/", "Put this code in the About me section of your public LeetCode profile."),
    GFG("https://www.geeksforgeeks.org/profile/", "Temporarily add this code to your GeeksforGeeks profile name. You can remove it after verification."),
    CODECHEF("https://www.codechef.com/users/", "Temporarily add this code to Your Name under General in your CodeChef profile settings. You can remove it after verification."),
    CODEFORCES("https://codeforces.com/profile/", "Put this code in the first name or organization field of your Codeforces profile."),
    HACKERRANK("https://www.hackerrank.com/profile/", "On your HackerRank profile, click the pencil beside your name and temporarily add this code to First Name. Save, verify here, then restore your name.");

    private final String profileBase;
    private final String instruction;
    Platform(String profileBase, String instruction) {
        this.profileBase = profileBase;
        this.instruction = instruction;
    }
    public String profileUrl(String username) { return profileBase + username; }
    public boolean supportsImport() { return this != HACKERRANK; }
    public String challenge(String stored) {
        if (this != GFG && this != HACKERRANK) return stored;
        String suffix = stored.substring("codeorbit-".length());
        StringBuilder result = new StringBuilder("codeorbit");
        for (char ch : suffix.toCharArray()) result.append((char) ('a' + Character.digit(ch, 16)));
        return result.toString();
    }
    public String instructions() {
        return instruction == null ? "Automatic verification is not available for this platform yet" : instruction;
    }
}
