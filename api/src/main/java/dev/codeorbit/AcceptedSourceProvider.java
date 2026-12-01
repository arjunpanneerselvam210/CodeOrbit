package dev.codeorbit;

import java.util.UUID;

/**
 * Implement only for a permitted source that proves the linked account owns this accepted revision.
 */
interface AcceptedSourceProvider {
  String platform();

  byte[] acceptedSource(
      UUID owner, UUID link, String handle, String submission, String problem, String language);
}
