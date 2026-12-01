package dev.codeorbit;

import java.io.*;
import java.net.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.Semaphore;
import org.springframework.stereotype.Component;
import tools.jackson.databind.*;

@Component
class CodeforcesProvider implements PracticeProvider {
  private final ObjectMapper mapper;
  private final Semaphore slot = new Semaphore(1);
  private long nextCall;

  CodeforcesProvider(ObjectMapper mapper) {
    this.mapper = mapper;
  }

  public String platform() {
    return "codeforces";
  }

  public Set<String> capabilities() {
    return Set.of(
        "rating", "recentAccepted", "topics", "language", "timestamps", "nativeDifficulty");
  }

  private JsonNode read(String path) throws IOException {
    long delay = nextCall - System.currentTimeMillis();
    if (delay > 2500) throw new IOException("Provider cooldown");
    if (delay > 0)
      try {
        Thread.sleep(delay);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IOException(e);
      }
    var connection =
        (HttpURLConnection)
            URI.create("https://codeforces.com/api/" + path).toURL().openConnection();
    connection.setInstanceFollowRedirects(false);
    connection.setConnectTimeout(3000);
    connection.setReadTimeout(4000);
    nextCall = System.currentTimeMillis() + 2100;
    try {
      int status = connection.getResponseCode();
      if (status == 429) {
        nextCall =
            System.currentTimeMillis()
                + 1000L * Math.max(60, connection.getHeaderFieldInt("Retry-After", 60));
        throw new IOException("Provider rate limit");
      }
      if (status != 200) throw new IOException("Provider unavailable");
      try (var in = connection.getInputStream();
          var bytes = new ByteArrayOutputStream()) {
        byte[] chunk = new byte[8192];
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        for (int n; (n = in.read(chunk)) != -1; ) {
          if (bytes.size() + n > 512000 || System.nanoTime() > deadline)
            throw new IOException("Response exceeded bounds");
          bytes.write(chunk, 0, n);
        }
        var root = mapper.readTree(bytes.toByteArray());
        if (!"OK".equals(root.path("status").asText()) || !root.path("result").isArray()) {
          if (root.path("comment").asText().toLowerCase(Locale.ROOT).contains("limit"))
            nextCall = System.currentTimeMillis() + 60000;
          throw new IOException("Provider rejected request");
        }
        return root.path("result");
      }
    } finally {
      connection.disconnect();
    }
  }

  public Batch fetch(String handle) throws IOException {
    if (!handle.matches("[A-Za-z0-9_.-]{1,100}") || !slot.tryAcquire())
      throw new IOException("Provider busy or invalid handle");
    try {
      var user = read("user.info?handles=" + handle).path(0);
      if (!handle.equalsIgnoreCase(user.path("handle").asText()))
        throw new IOException("Account mismatch");
      List<Event> events = new ArrayList<>();
      int scanned = 0;
      for (int start : new int[] {1, 26}) {
        var page = read("user.status?handle=" + handle + "&from=" + start + "&count=25");
        if (page.size() > 25) throw new IOException("Invalid page");
        scanned += page.size();
        for (var row : page) parse(row, handle).ifPresent(events::add);
        if (page.size() < 25) break;
      }
      return new Batch(
          Instant.now(),
          "Codeforces public API",
          "Recent public history: "
              + scanned
              + " submissions scanned (limit 50). Identified solo accepts only.",
          user.path("rating").isIntegralNumber() ? user.path("rating").asInt() : null,
          null,
          events);
    } finally {
      slot.release();
    }
  }

  Optional<Event> submission(String handle, long contest, long id) throws IOException {
    if (!handle.matches("[A-Za-z0-9_.-]{1,100}") || !slot.tryAcquire())
      throw new IOException("Provider busy");
    try {
      var rows =
          read("contest.status?contestId=" + contest + "&handle=" + handle + "&from=1&count=50");
      for (var row : rows) {
        if (row.path("id").asLong() == id
            && row.path("problem").path("contestId").asLong() == contest) return parse(row, handle);
      }
      return Optional.empty();
    } finally {
      slot.release();
    }
  }

  static Optional<Event> parse(JsonNode row, String handle) {
    var members = row.path("author").path("members");
    var problem = row.path("problem");
    if (members.size() != 1
        || !handle.equalsIgnoreCase(members.path(0).path("handle").asText())
        || !"OK".equals(row.path("verdict").asText())
        || !row.path("id").isIntegralNumber()
        || !problem.path("contestId").isIntegralNumber()
        || !problem.path("index").isString()
        || !row.path("creationTimeSeconds").isIntegralNumber()
        || !row.path("programmingLanguage").isString()) return Optional.empty();
    var tags = new ArrayList<String>();
    for (var tag : problem.path("tags")) if (tag.isString()) tags.add(tag.asText());
    return Optional.of(
        new Event(
            row.path("id").asText(),
            problem.path("contestId").asText() + "/" + problem.path("index").asText(),
            problem.path("name").asText(),
            problem.path("rating").isIntegralNumber() ? problem.path("rating").asText() : null,
            tags,
            row.path("programmingLanguage").asText(),
            Instant.ofEpochSecond(row.path("creationTimeSeconds").asLong()),
            null,
            true));
  }
}
