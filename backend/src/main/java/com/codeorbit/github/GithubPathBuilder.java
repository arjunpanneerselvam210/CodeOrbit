package com.codeorbit.github;

import com.codeorbit.platform.Platform;
import java.util.Locale;
import java.util.Map;

public class GithubPathBuilder {
    private static final Map<String, String> EXTENSIONS = Map.ofEntries(
            Map.entry("java", "java"), Map.entry("c++", "cpp"), Map.entry("c", "c"),
            Map.entry("python", "py"), Map.entry("python3", "py"), Map.entry("javascript", "js"),
            Map.entry("typescript", "ts"), Map.entry("c#", "cs"), Map.entry("go", "go"),
            Map.entry("rust", "rs"), Map.entry("kotlin", "kt"), Map.entry("swift", "swift"),
            Map.entry("ruby", "rb"), Map.entry("php", "php"), Map.entry("sql", "sql"));

    public String folder(Platform platform, String problemId, String title) {
        String platformFolder = switch (platform) {
            case LEETCODE -> "Leetcode";
            case GFG -> "GeeksForGeeks";
            case CODECHEF -> "CodeChef";
            case HACKERRANK -> "HackerRank";
            case CODEFORCES -> "Codeforces";
        };
        String safeTitle = sanitize(title);
        String prefix = (platform == Platform.LEETCODE || platform == Platform.CODEFORCES)
                ? sanitize(problemId) + ". " : "";
        return platformFolder + "/" + prefix + safeTitle;
    }

    public String solution(Platform platform, String problemId, String title, String language, int version) {
        if (version < 1) throw new IllegalArgumentException("Version must be positive");
        String extension = EXTENSIONS.getOrDefault(language.trim().toLowerCase(Locale.ROOT), "txt");
        String suffix = version == 1 ? "" : " (" + version + ")";
        return folder(platform, problemId, title) + "/" + sanitize(title) + suffix + "." + extension;
    }

    private String sanitize(String value) {
        if (value == null) throw new IllegalArgumentException("Path component is required");
        String cleaned = value.replaceAll("[/\\\\:*?\"<>|\\p{Cntrl}]", "").trim()
                .replaceAll("^[.\\s]+|[.\\s]+$", "");
        if (cleaned.isBlank()) throw new IllegalArgumentException("Path component has no usable characters");
        return cleaned;
    }
}
