package dev.codeorbit;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.*;
import com.nimbusds.jwt.*;
import java.security.*;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class SessionTokens {
  private final byte[] key;
  private final SecureRandom random = new SecureRandom();

  SessionTokens(@Value("${CODEORBIT_JWT_KEY}") String encoded) {
    key = Base64.getDecoder().decode(encoded);
    if (key.length < 32) throw new IllegalArgumentException("JWT key requires 32 random bytes");
  }

  String randomToken(int bytes) {
    byte[] value = new byte[bytes];
    random.nextBytes(value);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
  }

  static String hash(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256")
                  .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  String issue(UUID session) {
    var claims =
        new JWTClaimsSet.Builder()
            .issuer("codeorbit")
            .audience("codeorbit-web")
            .subject(session.toString())
            .expirationTime(Date.from(Instant.now().plusSeconds(600)))
            .build();
    var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
    try {
      jwt.sign(new MACSigner(key));
      return jwt.serialize();
    } catch (JOSEException e) {
      throw new IllegalStateException(e);
    }
  }

  Optional<UUID> verify(String token) {
    try {
      var jwt = SignedJWT.parse(token);
      if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm())
          || !jwt.verify(new MACVerifier(key))) return Optional.empty();
      var claims = jwt.getJWTClaimsSet();
      if (!"codeorbit".equals(claims.getIssuer())
          || !List.of("codeorbit-web").equals(claims.getAudience())
          || claims.getExpirationTime() == null
          || !claims.getExpirationTime().toInstant().isAfter(Instant.now()))
        return Optional.empty();
      return Optional.of(UUID.fromString(claims.getSubject()));
    } catch (Exception e) {
      return Optional.empty();
    }
  }
}
