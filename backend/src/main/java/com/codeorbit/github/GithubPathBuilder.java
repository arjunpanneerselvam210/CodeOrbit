package com.codeorbit.github;

import com.codeorbit.platform.Platform;
import java.util.Locale;
import java.util.Map;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

public class GithubPathBuilder {
    private static final Map<String, String> EXTENSIONS = Map.ofEntries(
            Map.entry("java", "java"), Map.entry("c++", "cpp"), Map.entry("cpp", "cpp"), Map.entry("c", "c"),
            Map.entry("python", "py"), Map.entry("python3", "py"), Map.entry("javascript", "js"),
            Map.entry("typescript", "ts"), Map.entry("c#", "cs"), Map.entry("go", "go"),
            Map.entry("rust", "rs"), Map.entry("kotlin", "kt"), Map.entry("swift", "swift"),
            Map.entry("ruby", "rb"), Map.entry("php", "php"), Map.entry("sql", "sql"));
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("MM-dd-uuuu-HH-mm-ss", Locale.ROOT).withZone(ZoneOffset.UTC);

    public String folder(Platform platform, String problemId, String title) {
        String platformFolder = switch (platform) {
            case LEETCODE -> "Leetcode";
            case GFG -> "GeeksForGeeks";
            case CODECHEF -> "CodeChef";
            case HACKERRANK -> "HackerRank";
            case CODEFORCES -> "Codeforces";
        };
        String slug = slug(title);
        String id = problemId == null ? "" : problemId.trim();
        if (platform == Platform.LEETCODE && id.matches("[0-9]+")) {
            id = id.length() < 4 ? "0".repeat(4 - id.length()) + id : id;
            slug = id + "-" + slug;
        } else if (platform == Platform.CODEFORCES && id.matches("[0-9]+[A-Za-z][A-Za-z0-9]*")) {
            slug = id.toLowerCase(Locale.ROOT) + "-" + slug;
        }
        return platformFolder + "/" + slug;
    }

    public String solution(Platform platform, String problemId, String title, String language, Instant submittedAt, int version) {
        if (version < 1) throw new IllegalArgumentException("Version must be positive");
        String extension = EXTENSIONS.getOrDefault(language.trim().toLowerCase(Locale.ROOT), "txt");
        String suffix = version == 1 ? "" : " (" + version + ")";
        String folder = folder(platform, problemId, title);
        String name = folder.substring(folder.lastIndexOf('/') + 1);
        if (submittedAt == null) throw new IllegalArgumentException("Submission time is required");
        return folder + "/" + name + "-" + TIMESTAMP.format(submittedAt) + suffix + "." + extension;
    }

    private String slug(String value) {
        if (value == null) throw new IllegalArgumentException("Path component is required");
        String cleaned = value.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "-")
                .replaceAll("^-+|-+$", "");
        if (cleaned.isBlank()) throw new IllegalArgumentException("Path component has no usable characters");
        return cleaned.length() > 100 ? cleaned.substring(0, 100).replaceAll("-+$", "") : cleaned;
    }
}
