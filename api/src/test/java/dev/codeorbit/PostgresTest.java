package dev.codeorbit;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

abstract class PostgresTest {
  @DynamicPropertySource
  static void database(DynamicPropertyRegistry properties) {
    String url = System.getenv("CODEORBIT_TEST_DB_URL");
    if (url == null) {
      var pg = new PostgreSQLContainer("postgres:16.15-alpine");
      pg.start();
      properties.add("CODEORBIT_DB_URL", pg::getJdbcUrl);
      properties.add("CODEORBIT_DB_USER", pg::getUsername);
      properties.add("CODEORBIT_DB_PASSWORD", pg::getPassword);
    } else {
      properties.add("CODEORBIT_DB_URL", () -> url);
      properties.add("CODEORBIT_DB_USER", () -> System.getenv("CODEORBIT_TEST_DB_USER"));
      properties.add("CODEORBIT_DB_PASSWORD", () -> System.getenv("CODEORBIT_TEST_DB_PASSWORD"));
    }
    properties.add(
        "CODEORBIT_JWT_KEY", () -> java.util.Base64.getEncoder().encodeToString(new byte[32]));
  }
}
