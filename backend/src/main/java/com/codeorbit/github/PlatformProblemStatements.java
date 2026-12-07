package com.codeorbit.github;

import com.codeorbit.platform.Platform;
import com.codeorbit.problem.Problem;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;

/** Retrieves public statements without following redirects or trusting a submitted hostname. */
@Component
public class PlatformProblemStatements {
    public record Details(String statement, String difficulty) {}
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private static final Safelist SAFE = Safelist.basic()
            .addTags("h1", "h2", "h3", "pre", "code", "table", "thead", "tbody", "tr", "th", "td", "sup", "sub", "img", "div", "span")
            .addAttributes("img", "src", "alt").addProtocols("img", "src", "https");

    public Optional<Details> fetch(Problem problem) {
        try {
            URI input = URI.create(problem.getProblemUrl());
            if (!"https".equalsIgnoreCase(input.getScheme()) || input.getHost() == null || input.getPort() != -1) return Optional.empty();
            String path = input.getPath();
            String host = input.getHost().toLowerCase(java.util.Locale.ROOT);
            boolean cf = problem.getPlatform() == Platform.CODEFORCES && host.equals("codeforces.com")
                    && path.matches("/(?:problemset/problem/[0-9]+/[A-Za-z0-9]+|(?:contest|gym)/[0-9]+/problem/[A-Za-z0-9]+)/?");
            boolean hr = problem.getPlatform() == Platform.HACKERRANK && host.equals("www.hackerrank.com")
                    && path.matches("/challenges/[A-Za-z0-9-]+/problem/?");
            boolean gfg = problem.getPlatform() == Platform.GFG && host.equals("www.geeksforgeeks.org")
                    && path.matches("/problems/[A-Za-z0-9-]+/[0-9]+/?");
            boolean chef = problem.getPlatform() == Platform.CODECHEF && host.equals("www.codechef.com")
                    && path.matches("/(?:[A-Za-z0-9_-]+/)*problems/[A-Za-z0-9_-]+/?");
            if (!cf && !hr && !gfg && !chef) return Optional.empty();
            String slug = hr ? path.split("/")[2] : null;
            String chefId = chef ? path.replaceAll("/$", "").substring(path.replaceAll("/$", "").lastIndexOf('/') + 1) : null;
            if (chef && !chefId.equalsIgnoreCase(problem.getPlatformProblemId())) return Optional.empty();
            URI safeUrl = URI.create("https://" + host + (hr ? "/rest/contests/master/challenges/" + slug : chef ? "/api/contests/PRACTICE/problems/" + chefId : path));
            var response = client.send(HttpRequest.newBuilder(safeUrl).timeout(Duration.ofSeconds(8))
                    .header("User-Agent", "Mozilla/5.0 CodeOrbit").GET().build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200 || response.body().length() > 2_000_000) return Optional.empty();
            if (gfg) return extractGfg(response.body(), safeUrl.toString(), path.split("/")[2]);
            if (hr) return extractHackerRank(response.body(), slug);
            if (chef) return extractCodeChef(response.body(), chefId);
            return extractCodeforces(response.body(), safeUrl.toString())
                    .map(statement -> new Details(statement, null));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    static Optional<Details> extractCodeChef(String json, String id) {
        try {
            var root = new ObjectMapper().readTree(json);
            if (!"success".equals(root.path("status").asText()) || !id.equalsIgnoreCase(root.path("problem_code").asText())) return Optional.empty();
            var components = root.path("problemComponents");
            String statement = components.path("statement").asText("").trim();
            if (statement.isBlank() || statement.length() > 100_000) return Optional.empty();
            statement = sanitizeMarkdownHtml(statement);
            for (String[] section : new String[][] {{"inputFormat", "Input Format"}, {"outputFormat", "Output Format"}, {"constraints", "Constraints"}, {"subtasks", "Subtasks"}}) {
                String value = components.path(section[0]).asText("").trim();
                if (components.path(section[0] + "State").asBoolean(false) && !value.isBlank() && value.length() <= 10000)
                    statement += "\n\n### " + section[1] + "\n\n" + sanitizeMarkdownHtml(value);
            }
            int number = 0;
            for (var sample : components.path("sampleTestCases")) {
                if (sample.path("isDeleted").asBoolean(false) || ++number > 20) continue;
                String input = sample.path("input").asText("");
                String output = sample.path("output").asText("");
                if (input.length() > 10000 || output.length() > 10000) continue;
                statement += "\n\n### Sample " + number + "\n\n**Input**\n\n```\n" + input.replace("```", "` ` `").strip() + "\n```\n\n**Output**\n\n```\n" + output.replace("```", "` ` `").strip() + "\n```";
                String explanation = sample.path("explanation").asText("").trim();
                if (!explanation.isBlank() && explanation.length() <= 10000) statement += "\n\n**Explanation**\n\n" + sanitizeMarkdownHtml(explanation);
            }
            return statement.length() <= 100_000 ? Optional.of(new Details(statement, null)) : Optional.empty();
        } catch (Exception e) { return Optional.empty(); }
    }

    static Optional<String> extract(String page, String base, String selector) {
        var node = Jsoup.parse(page, base).selectFirst(selector);
        if (node == null || node.text().isBlank()) return Optional.empty();
        return clean(node.html(), base);
    }

    static Optional<String> extractCodeforces(String page, String base) {
        var node = Jsoup.parse(page, base).selectFirst(".problem-statement");
        if (node == null || node.text().isBlank()) return Optional.empty();
        node.select("script, style").remove();
        StringBuilder out = new StringBuilder();
        codeforcesMarkdown(node, out);
        String result = out.toString().replace("$$$", "$").replaceAll("[ \\t]+\\n", "\n")
                .replaceAll("\\n{3,}", "\n\n").strip();
        return result.isBlank() || result.length() > 100_000 ? Optional.empty() : Optional.of(result);
    }

    private static void codeforcesMarkdown(org.jsoup.nodes.Node node, StringBuilder out) {
        if (node instanceof org.jsoup.nodes.TextNode text) {
            out.append(text.getWholeText());
            return;
        }
        if (!(node instanceof org.jsoup.nodes.Element element)) return;
        String tag = element.normalName();
        if (tag.equals("br")) { out.append('\n'); return; }
        if (tag.equals("sup") || tag.equals("sub")) {
            out.append('<').append(tag).append('>');
            out.append(org.jsoup.parser.Parser.unescapeEntities(element.text(), false)
                    .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"));
            out.append("</").append(tag).append('>');
            return;
        }
        if (tag.equals("pre")) {
            String sample = element.hasAttr("data-content") ? element.attr("data-content") : element.wholeText();
            out.append("\n\n```\n").append(sample.replace("```", "` ` `").strip()).append("\n```\n\n");
            return;
        }
        boolean block = java.util.Set.of("div", "p", "ul", "ol", "li", "h1", "h2", "h3").contains(tag);
        if (block) out.append("\n\n");
        if (tag.equals("li")) out.append("- ");
        for (var child : element.childNodes()) codeforcesMarkdown(child, out);
        if (block) out.append("\n\n");
    }

    static Optional<Details> extractGfg(String page, String base, String slug) {
        try {
            var script = Jsoup.parse(page).selectFirst("script#__NEXT_DATA__");
            if (script == null) return Optional.empty();
            var problem = new ObjectMapper().readTree(script.data()).at("/props/pageProps/initialState/problemData/allData/probData");
            if (!slug.equals(problem.path("slug").asText()) || problem.path("publish").asInt() != 1
                    || !"public".equalsIgnoreCase(problem.path("visibility_text").asText())) return Optional.empty();
            String html = problem.path("problem_question").asText("");
            if (html.isBlank()) return Optional.empty();
            String constraints = problem.path("constraints_display").asText("");
            if (!constraints.isBlank() && !Jsoup.parse(html).text().toLowerCase(java.util.Locale.ROOT).contains("constraints"))
                html += "<p><strong>Constraints:</strong> " + new org.jsoup.nodes.TextNode(constraints).outerHtml() + "</p>";
            String level = problem.path("difficulty").asText("").trim();
            if (!java.util.Set.of("School", "Basic", "Easy", "Medium", "Hard").contains(level)) level = null;
            final String difficulty = level;
            return clean(html, base).map(statement -> new Details(statement, difficulty));
        } catch (Exception e) { return Optional.empty(); }
    }

    static Optional<Details> extractHackerRank(String json, String slug) {
        try {
            var model = new ObjectMapper().readTree(json).path("model");
            if (!slug.equals(model.path("slug").asText())) return Optional.empty();
            String statement = model.path("problem_statement").asText("").trim();
            if (statement.isBlank() || statement.length() > 100_000) return Optional.empty();
            // Keep source Markdown and math; permit only safe HTML used by some questions.
            statement = sanitizeMarkdownHtml(statement);
            for (String[] section : new String[][] {{"input_format", "Input format"}, {"output_format", "Output format"}, {"constraints", "Constraints"}}) {
                String value = model.path(section[0]).asText("").trim();
                if (!value.isBlank() && value.length() <= 10_000) statement += "\n\n**" + section[1] + "**\n\n" + sanitizeMarkdownHtml(value);
            }
            var body = Jsoup.parse(model.path("body_html").asText(""));
            for (String[] sample : new String[][] {{".challenge_sample_input_body pre", "Sample Input"}, {".challenge_sample_output_body pre", "Sample Output"}}) {
                var pre = body.selectFirst(sample[0]);
                if (pre != null && !pre.text().isBlank() && pre.wholeText().length() <= 10_000)
                    statement += "\n\n**" + sample[1] + "**\n\n```\n" + pre.wholeText().replace("```", "` ` `").strip() + "\n```";
            }
            String difficulty = model.path("difficulty_name").asText("");
            if (!java.util.Set.of("Easy", "Medium", "Hard").contains(difficulty)) difficulty = null;
            return Optional.of(new Details(statement, difficulty));
        } catch (Exception e) { return Optional.empty(); }
    }

    private static String sanitizeMarkdownHtml(String text) {
        return Jsoup.clean(text, "", SAFE, new org.jsoup.nodes.Document.OutputSettings().prettyPrint(false));
    }

    private static Optional<String> clean(String html, String base) {
        String safe = Jsoup.clean(html, base, SAFE, new org.jsoup.nodes.Document.OutputSettings().prettyPrint(false));
        return safe.isBlank() || safe.length() > 100_000 ? Optional.empty() : Optional.of(safe);
    }
}
