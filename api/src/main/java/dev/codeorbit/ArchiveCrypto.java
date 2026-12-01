package dev.codeorbit;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class ArchiveCrypto {
  private final byte[] key;
  private final SecureRandom random = new SecureRandom();

  ArchiveCrypto(@Value("${CODEORBIT_ARCHIVE_KEY:}") String encoded) {
    key = encoded.isBlank() ? new byte[0] : Base64.getDecoder().decode(encoded);
    if (key.length != 0 && key.length != 32)
      throw new IllegalArgumentException("Archive key requires 32 bytes");
  }

  boolean enabled() {
    return key.length == 32;
  }

  byte[] seal(String context, byte[] value) {
    byte[] nonce = new byte[12];
    random.nextBytes(nonce);
    byte[] ciphertext = crypt(Cipher.ENCRYPT_MODE, context, nonce, value);
    return ByteBuffer.allocate(12 + ciphertext.length).put(nonce).put(ciphertext).array();
  }

  byte[] open(String context, byte[] value) {
    return crypt(
        Cipher.DECRYPT_MODE,
        context,
        Arrays.copyOf(value, 12),
        Arrays.copyOfRange(value, 12, value.length));
  }

  private byte[] crypt(int mode, String context, byte[] nonce, byte[] value) {
    try {
      var cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
      cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
      return cipher.doFinal(value);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Archive key unavailable or invalid");
    }
  }
}
