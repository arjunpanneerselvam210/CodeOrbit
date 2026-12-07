package com.codeorbit.github;

import com.codeorbit.problem.Problem;
import com.codeorbit.platform.Platform;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.util.Map;
import java.util.Optional;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/** Public LeetCode data is best effort; a failed lookup must not block saving code. */
@Component
public class LeetCodeProblemDetails {
    private static final String QUERY = """
            query Question($titleSlug: String!) {
              question(titleSlug: $titleSlug) { questionFrontendId title difficulty content isPaidOnly topicTags { slug } }
            }
            """;
    private static final Safelist SAFE = Safelist.basic()
            .addTags("h1", "h2", "h3", "pre", "code", "table", "thead", "tbody", "tr", "th", "td", "sup", "sub", "img")
            .addAttributes("img", "src", "alt")
            .addProtocols("img", "src", "https");
    private final RestTemplate http;
    public LeetCodeProblemDetails(RestTemplate http) { this.http = http; }
    public record Details(String number, String difficulty, String statement, java.util.List<String> topics) {
        public Details(String number, String difficulty, String statement) { this(number, difficulty, statement, java.util.List.of()); }
    }
    private static final Map<String,String> TOPICS = Map.ofEntries(
            Map.entry("array", "Arrays"), Map.entry("string", "Strings"), Map.entry("hash-table", "Hashing"),
            Map.entry("two-pointers", "Two Pointers"), Map.entry("sliding-window", "Sliding Window"),
            Map.entry("binary-search", "Binary Search"), Map.entry("linked-list", "Linked List"),
            Map.entry("stack", "Stack"), Map.entry("queue", "Queue"), Map.entry("tree", "Trees"),
            Map.entry("graph", "Graphs"), Map.entry("dynamic-programming", "Dynamic Programming"),
            Map.entry("greedy", "Greedy"), Map.entry("backtracking", "Backtracking"),
            Map.entry("heap-priority-queue", "Heap"), Map.entry("recursion", "Recursion"), Map.entry("sorting", "Sorting"));

    public Optional<Details> fetch(Problem problem) {
        if (problem.getPlatform() != Platform.LEETCODE) return Optional.empty();
        try {
            URI url = URI.create(problem.getProblemUrl());
            if (!"https".equalsIgnoreCase(url.getScheme()) || !"leetcode.com".equalsIgnoreCase(url.getHost())) return Optional.empty();
            var match = java.util.regex.Pattern.compile("^/problems/([a-zA-Z0-9-]+)/?$").matcher(url.getPath());
            if (!match.matches()) return Optional.empty();
            JsonNode response = http.postForObject("https://leetcode.com/graphql",
                    Map.of("query", QUERY, "variables", Map.of("titleSlug", match.group(1))), JsonNode.class);
            JsonNode question = response == null ? null : response.path("data").path("question");
            if (question == null || !question.isObject() || question.path("isPaidOnly").asBoolean(true)) return Optional.empty();
            String number = question.path("questionFrontendId").asText("");
            String difficulty = question.path("difficulty").asText("");
            String html = question.path("content").asText("");
            if (!number.matches("[0-9]{1,9}") || !java.util.Set.of("Easy", "Medium", "Hard").contains(difficulty)
                    || html.isBlank() || html.length() > 100_000) return Optional.empty();
            String safe = Jsoup.clean(html, "https://leetcode.com", SAFE, new org.jsoup.nodes.Document.OutputSettings().prettyPrint(false));
            var topics = new java.util.LinkedHashSet<String>();
            question.path("topicTags").forEach(tag -> { String mapped = TOPICS.get(tag.path("slug").asText()); if (mapped != null) topics.add(mapped); });
            return safe.isBlank() ? Optional.empty() : Optional.of(new Details(number, difficulty, safe, java.util.List.copyOf(topics)));
        } catch (IllegalArgumentException | RestClientException e) {
            return Optional.empty();
        }
    }
}
