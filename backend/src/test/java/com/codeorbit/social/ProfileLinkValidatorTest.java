package com.codeorbit.social;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ProfileLinkValidatorTest {
 @Test void acceptsOnlyExpectedHttpsDomain() {
  var domains=Set.of("github.com");
  assertTrue(ProfileLinkValidator.valid("https://github.com/example",domains));
  assertTrue(ProfileLinkValidator.valid("https://www.github.com/example",domains));
  assertFalse(ProfileLinkValidator.valid("http://github.com/example",domains));
  assertFalse(ProfileLinkValidator.valid("javascript:alert(1)",domains));
  assertFalse(ProfileLinkValidator.valid("https://github.com.evil.test/",domains));
  assertFalse(ProfileLinkValidator.valid("https://github.com@evil.test/",domains));
 }
}
