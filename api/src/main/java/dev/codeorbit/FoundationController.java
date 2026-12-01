package dev.codeorbit;

import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class FoundationController {
  private final JdbcClient database;

  private final ProviderCatalog providers;

  FoundationController(JdbcClient database, ProviderCatalog providers) {
    this.database = database;
    this.providers = providers;
  }

  @GetMapping("/api/health")
  ResponseEntity<Map<String, String>> health() {
    try {
      database.sql("SELECT 1 FROM platform_capability LIMIT 1").query(Integer.class).single();
      return ResponseEntity.ok(Map.of("status", "UP"));
    } catch (DataAccessException ex) {
      return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("status", "DOWN"));
    }
  }

  @GetMapping("/api/platforms")
  List<Platform> platforms() {
    return database
        .sql(
            """
            SELECT slug, display_name, availability, detail
            FROM platform_capability
            ORDER BY display_order
            """)
        .query(
            (row, index) ->
                new Platform(
                    row.getString("slug"),
                    row.getString("display_name"),
                    row.getString("availability"),
                    row.getString("detail"),
                    providers.get(row.getString("slug")).capabilities()))
        .list();
  }

  record Platform(
      String slug,
      String name,
      String availability,
      String detail,
      java.util.Set<String> capabilities) {}
}
