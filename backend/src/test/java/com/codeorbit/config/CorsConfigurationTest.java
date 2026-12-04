package com.codeorbit.config;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import static org.assertj.core.api.Assertions.assertThat;
class CorsConfigurationTest {
 @Test void allowsBothConfiguredFrontendsAndExtensionOnly() {
  var source=new SecurityConfig().corsConfigurationSource("http://localhost:8081","chrome-extension://example","http://localhost:5173");
  var request=new MockHttpServletRequest("OPTIONS","/api/auth/login");
  var cors=source.getCorsConfiguration(request);
  assertThat(cors).isNotNull();
  assertThat(cors.checkOrigin("http://localhost:8081")).isEqualTo("http://localhost:8081");
  assertThat(cors.checkOrigin("http://localhost:5173")).isEqualTo("http://localhost:5173");
  assertThat(cors.checkOrigin("chrome-extension://example")).isEqualTo("chrome-extension://example");
  assertThat(cors.checkOrigin("https://untrusted.example")).isNull();
 }
}
