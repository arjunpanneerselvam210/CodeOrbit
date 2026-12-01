package dev.codeorbit;

import java.io.IOException;
import java.time.*;
import java.util.*;

interface PracticeProvider {
  String platform();

  Set<String> capabilities();

  Batch fetch(String handle) throws IOException;

  record Event(
      String submissionId,
      String problemId,
      String title,
      String difficulty,
      List<String> topics,
      String language,
      Instant occurredAt,
      LocalDate providerDate,
      boolean accepted) {}

  /** Both counts describe the same provider catalog at the batch sample time. */
  record Catalog(int solved, int size) {
    public Catalog {
      if (size < 1 || solved < 0 || solved > size)
        throw new IllegalArgumentException("Invalid catalog coverage");
    }
  }

  record Batch(
      Instant sampledAt,
      String source,
      String coverage,
      Integer rating,
      Integer reportedSolved,
      List<Event> events,
      Catalog catalog) {
    Batch(
        Instant sampledAt,
        String source,
        String coverage,
        Integer rating,
        Integer reportedSolved,
        List<Event> events) {
      this(sampledAt, source, coverage, rating, reportedSolved, events, null);
    }
  }
}
