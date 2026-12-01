package dev.codeorbit;

import static org.junit.jupiter.api.Assertions.*;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;

class SessionTokensTest {
  private final byte[] key = new byte[64];
  private final SessionTokens tokens = new SessionTokens(Base64.getEncoder().encodeToString(key));
  private final UUID id = UUID.randomUUID();

  String signed(
      String issuer, String audience, long seconds, JWSAlgorithm algorithm, byte[] signingKey)
      throws Exception {
    var claims =
        new JWTClaimsSet.Builder()
            .subject(id.toString())
            .issuer(issuer)
            .audience(audience)
            .expirationTime(Date.from(Instant.now().plusSeconds(seconds)))
            .build();
    var jwt = new SignedJWT(new JWSHeader(algorithm), claims);
    jwt.sign(new MACSigner(signingKey));
    return jwt.serialize();
  }

  @Test
  void validatesEveryTokenBoundary() throws Exception {
    assertEquals(Optional.of(id), tokens.verify(tokens.issue(id)));
    assertTrue(
        tokens.verify(signed("codeorbit", "codeorbit-web", -1, JWSAlgorithm.HS256, key)).isEmpty());
    assertTrue(
        tokens.verify(signed("other", "codeorbit-web", 60, JWSAlgorithm.HS256, key)).isEmpty());
    assertTrue(
        tokens.verify(signed("codeorbit", "extension", 60, JWSAlgorithm.HS256, key)).isEmpty());
    assertTrue(
        tokens.verify(signed("codeorbit", "codeorbit-web", 60, JWSAlgorithm.HS512, key)).isEmpty());
    byte[] different = key.clone();
    different[0] = 1;
    assertTrue(
        tokens
            .verify(signed("codeorbit", "codeorbit-web", 60, JWSAlgorithm.HS256, different))
            .isEmpty());
  }
}
