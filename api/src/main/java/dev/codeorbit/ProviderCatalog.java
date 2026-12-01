package dev.codeorbit;

import java.util.*;
import org.springframework.stereotype.Component;

@Component
class ProviderCatalog {
  private final Map<String, PracticeProvider> adapters;

  ProviderCatalog(CodeforcesProvider codeforces) {
    adapters = new HashMap<>();
    for (String platform : List.of("leetcode", "geeksforgeeks", "codechef", "hackerrank"))
      adapters.put(platform, new Unavailable(platform));
    adapters.put(codeforces.platform(), codeforces);
  }

  PracticeProvider get(String platform) {
    return adapters.get(platform);
  }

  private record Unavailable(String platform) implements PracticeProvider {
    public Set<String> capabilities() {
      return Set.of();
    }

    public Batch fetch(String handle) {
      throw new UnsupportedOperationException("No permitted import source");
    }
  }
}
