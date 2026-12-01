package dev.codeorbit;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class CodeforcesProviderTest {
  @Test
  void consumesOnlyIdentifiableSoloAcceptedSubmissions() {
    var mapper = new ObjectMapper();
    var row = mapper.createObjectNode();
    row.put("id", 7)
        .put("verdict", "OK")
        .put("creationTimeSeconds", 123)
        .put("programmingLanguage", "GNU C++20");
    var members = row.putObject("author").putArray("members");
    members.addObject().put("handle", "Alice");
    var problem = row.putObject("problem");
    problem.put("contestId", 5).put("index", "B").put("rating", 1300).put("name", "Fixture");
    problem.putArray("tags").add("math").add("implementation");
    var event = CodeforcesProvider.parse(row, "alice").orElseThrow();
    assertEquals("5/B", event.problemId());
    assertEquals("7", event.submissionId());
    assertEquals("1300", event.difficulty());
    assertEquals(2, event.topics().size());
    assertEquals("GNU C++20", event.language());
    assertEquals(123, event.occurredAt().getEpochSecond());
    assertTrue(CodeforcesProvider.parse(row, "bob").isEmpty());
    row.put("verdict", "WRONG_ANSWER");
    assertTrue(CodeforcesProvider.parse(row, "alice").isEmpty());
    row.put("verdict", "OK");
    members.addObject().put("handle", "Bob");
    assertTrue(CodeforcesProvider.parse(row, "alice").isEmpty());
  }
}
