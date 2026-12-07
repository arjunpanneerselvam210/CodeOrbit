package com.codeorbit.github;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import java.util.Optional;
import com.codeorbit.problem.Problem;
import com.codeorbit.submission.Submission;
import org.junit.jupiter.api.Test;

class PlatformProblemStatementsTest {
    @Test void codeChefUsesRealComponentsAndPreservesSamples() {
        String json = "{\"status\":\"success\",\"problem_code\":\"SUM\",\"body\":\"An unrelated template\",\"problemComponents\":{\"statement\":\"Add $a$ and $b$.<script>bad()</script>\",\"inputFormatState\":true,\"inputFormat\":\"Two integers\",\"constraintsState\":true,\"constraints\":\"$1 \\\\leq a$\",\"subtasksState\":false,\"subtasks\":\"not shown\",\"sampleTestCases\":[{\"input\":\"2 3\",\"output\":\"5\"}]}}";
        assertThat(PlatformProblemStatements.extractCodeChef(json, "SUM")).hasValueSatisfying(value ->
                assertThat(value.statement()).contains("Add $a$ and $b$.", "Two integers", "Constraints", "```\n2 3\n```", "```\n5\n```")
                        .doesNotContain("unrelated template", "bad()", "not shown"));
        assertThat(PlatformProblemStatements.extractCodeChef(json, "OTHER")).isEmpty();
    }

    @Test void updatesLegacyCodeChefReadmeWithoutLosingNotes() {
        var problem = mock(Problem.class); var submission = mock(Submission.class);
        when(submission.getProblem()).thenReturn(problem);
        when(submission.getPlatform()).thenReturn(com.codeorbit.platform.Platform.CODECHEF);
        when(problem.getTitle()).thenReturn("Sum");
        when(problem.getProblemUrl()).thenReturn("https://www.codechef.com/problems/SUM");
        String old = "# Sum\n\nPlatform: CODECHEF\n\nDifficulty: Not available\n\nProblem: https://www.codechef.com/problems/SUM\n\n## Java\n\nMy notes";
        String result = GithubSyncService.readme(old, submission, "<!-- marker -->", Optional.empty(), Optional.of(new PlatformProblemStatements.Details("Add two numbers.", null)));
        assertThat(result).contains("## Problem statement\n\nAdd two numbers.", "## Java\n\nMy notes");
    }
    @Test void extractsAndSanitizesPublicStatement() {
        String page = "<div class='challenge-body-html'><p>Find the sum.</p><script>bad()</script></div>";
        var statement = PlatformProblemStatements.extract(page, "https://www.hackerrank.com/", ".challenge-body-html");
        assertThat(statement).hasValueSatisfying(value -> {
            assertThat(value).contains("Find the sum.");
            assertThat(value).doesNotContain("bad()");
        });
    }

    @Test void codeforcesStatementKeepsMathParagraphsAndSamples() {
        String page = "<div class='problem-statement'><p>Given $$$a$$$ and $$$b$$$.</p><p>Find their sum.</p><div>Input<pre>1<br>2 3</pre></div><script>bad()</script></div>";
        assertThat(PlatformProblemStatements.extractCodeforces(page, "https://codeforces.com/"))
                .hasValueSatisfying(value -> assertThat(value).contains("Given $a$ and $b$.", "\n\nFind their sum.", "```\n1\n2 3\n```").doesNotContain("$$$", "bad()"));
    }

    @Test void codeforcesSampleUsesOriginalLineBreaks() {
        String page = "<div class='problem-statement'><pre data-content='3&#10;6 4&#10;5 1&#10;4 5&#10;'><div>3</div><div>6 4</div><div>5 1</div><div>4 5</div></pre></div>";
        assertThat(PlatformProblemStatements.extractCodeforces(page, "https://codeforces.com/"))
                .hasValueSatisfying(value -> assertThat(value).contains("```\n3\n6 4\n5 1\n4 5\n```"));
    }

    @Test void codeforcesRetainsSuperscriptsAndSubscripts() {
        String page = "<div class='problem-statement'><p>n &lt;= 10<sup>9</sup> and a<sub>i</sub></p></div>";
        assertThat(PlatformProblemStatements.extractCodeforces(page, "https://codeforces.com/"))
                .hasValueSatisfying(value -> assertThat(value).contains("10<sup>9</sup>", "a<sub>i</sub>"));
    }

    @Test void missingStatementDoesNotInventContent() {
        assertThat(PlatformProblemStatements.extract("<p>Unavailable</p>", "https://codeforces.com/", ".problem-statement")).isEmpty();
    }

    @Test void extractsOnlyMatchingPublicGfgQuestion() {
        String page = "<script id='__NEXT_DATA__' type='application/json'>" +
                "{\"props\":{\"pageProps\":{\"initialState\":{\"problemData\":{\"allData\":{\"probData\":" +
                "{\"slug\":\"sum\",\"publish\":1,\"visibility_text\":\"public\",\"difficulty\":\"Basic\",\"problem_question\":\"<p>Find the sum.</p>\"}}}}}}}</script>";
        assertThat(PlatformProblemStatements.extractGfg(page, "https://www.geeksforgeeks.org/", "sum")).hasValueSatisfying(value -> {
            assertThat(value.statement()).contains("Find the sum.");
            assertThat(value.difficulty()).isEqualTo("Basic");
        });
        assertThat(PlatformProblemStatements.extractGfg(page, "https://www.geeksforgeeks.org/", "different")).isEmpty();
        assertThat(PlatformProblemStatements.extractGfg(page.replace("public", "private"), "https://www.geeksforgeeks.org/", "sum")).isEmpty();
    }

    @Test void readmeUsesThePlatformsActualDifficulty() {
        var problem = mock(Problem.class);
        var submission = mock(Submission.class);
        when(submission.getProblem()).thenReturn(problem);
        when(problem.getTitle()).thenReturn("Sum");
        when(problem.getProblemUrl()).thenReturn("https://www.geeksforgeeks.org/problems/sum/1");
        String readme = GithubSyncService.readme("", submission, "<!-- marker -->", Optional.empty(),
                Optional.of(new PlatformProblemStatements.Details("<p>Sum numbers.</p>", "Basic")));
        assertThat(readme).contains("## Basic", "Sum numbers.").doesNotContain("Not available");
    }

    @Test void fillsOnlyGeneratedPlaceholderAndPreservesNotes() {
        var problem = mock(Problem.class);
        var submission = mock(Submission.class);
        when(submission.getProblem()).thenReturn(problem);
        when(problem.getTitle()).thenReturn("Sum");
        when(problem.getProblemUrl()).thenReturn("https://example.com/sum");
        String previous = "# [Sum](https://example.com/sum)\n\n## Easy\n\n---\n\nProblem statement unavailable. Follow the problem link above.\n\n<!-- codeorbit-submission-1 -->\n\nMy notes";
        var details = Optional.of(new PlatformProblemStatements.Details("A recovered question.", "Easy"));
        String result = GithubSyncService.readme(previous, submission, "<!-- codeorbit-submission-2 -->", Optional.empty(), details);
        assertThat(result).contains("A recovered question.", "My notes", "<!-- codeorbit-submission-1 -->", "<!-- codeorbit-submission-2 -->").doesNotContain("Problem statement unavailable.");
        String custom = "My README says: Problem statement unavailable. Follow the problem link above.";
        assertThat(GithubSyncService.readme(custom, submission, "<!-- marker -->", Optional.empty(), details)).startsWith(custom);
    }

    @Test void hackerRankPreservesSafeHtmlAndRejectsScripts() {
        String json = "{\"model\":{\"slug\":\"compare\",\"problem_statement\":\"Compare <em>a</em>.\\n\\n<ul><li>First</li><li>Second</li></ul><script>evil()</script>\"}}";
        assertThat(PlatformProblemStatements.extractHackerRank(json, "compare"))
                .hasValueSatisfying(value -> assertThat(value.statement()).contains("<em>a</em>", "<ul>", "<li>First</li>").doesNotContain("&lt;em&gt;", "evil()"));
    }

    @Test void hackerRankUsesSourceMarkdownAndReadableSamples() {
        String json = "{\"model\":{\"slug\":\"sum\",\"difficulty_name\":\"Easy\",\"problem_statement\":\"Add $a$ and $b$.\\n\\n- First\\n- Second\",\"constraints\":\"1 <= a\",\"body_html\":\"<div class='challenge_sample_input_body'><pre>2 3</pre></div><div class='challenge_sample_output_body'><pre>5</pre></div>\"}}";
        assertThat(PlatformProblemStatements.extractHackerRank(json, "sum")).hasValueSatisfying(value -> {
            assertThat(value.difficulty()).isEqualTo("Easy");
            assertThat(value.statement()).contains("Add $a$ and $b$.\n\n- First\n- Second", "1 &lt;= a", "**Constraints**", "**Sample Input**", "2 3", "**Sample Output**");
        });
        assertThat(PlatformProblemStatements.extractHackerRank(json, "different")).isEmpty();
    }
}
