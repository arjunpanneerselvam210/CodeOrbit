package com.codeorbit.github;

import com.codeorbit.platform.Platform;
import com.codeorbit.problem.Problem;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import org.springframework.http.MediaType;

class LeetCodeProblemDetailsTest {
    @Test void readsPublicQuestionAndRemovesUnsafeHtml() {
        RestTemplate http = new RestTemplate();
        var server = MockRestServiceServer.createServer(http);
        server.expect(requestTo("https://leetcode.com/graphql")).andRespond(withSuccess("""
                {"data":{"question":{"questionFrontendId":"1","difficulty":"Easy","isPaidOnly":false,"content":"<p>Find two numbers</p><script>alert(1)</script>","topicTags":[{"slug":"array"},{"slug":"hash-table"},{"slug":"unknown"}]}}}
                """, MediaType.APPLICATION_JSON));
        var problem = new Problem(); problem.setPlatform(Platform.LEETCODE); problem.setProblemUrl("https://leetcode.com/problems/two-sum/");
        var details = new LeetCodeProblemDetails(http).fetch(problem).orElseThrow();
        assertThat(details.number()).isEqualTo("1");
        assertThat(details.topics()).containsExactly("Arrays", "Hashing");
        assertThat(details.statement()).contains("Find two numbers").doesNotContain("<script>", "alert(1)");
        server.verify();
    }
    @Test void ignoresOtherHostsAndPaidQuestions() {
        RestTemplate http = new RestTemplate(); var server = MockRestServiceServer.createServer(http);
        var problem = new Problem(); problem.setPlatform(Platform.LEETCODE); problem.setProblemUrl("https://example.com/problems/two-sum/");
        assertThat(new LeetCodeProblemDetails(http).fetch(problem)).isEmpty();
        server.expect(requestTo("https://leetcode.com/graphql")).andRespond(withSuccess("""
                {"data":{"question":{"questionFrontendId":"1","difficulty":"Easy","isPaidOnly":true,"content":"<p>Private</p>"}}}
                """, MediaType.APPLICATION_JSON));
        problem.setProblemUrl("https://leetcode.com/problems/two-sum/");
        assertThat(new LeetCodeProblemDetails(http).fetch(problem)).isEmpty(); server.verify();
    }
}
