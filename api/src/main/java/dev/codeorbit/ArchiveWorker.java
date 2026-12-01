package dev.codeorbit;

import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
class ArchiveWorker {
  private final Archives archives;

  ArchiveWorker(Archives archives) {
    this.archives = archives;
  }

  @Scheduled(
      fixedDelayString = "${codeorbit.archive.poll-ms:5000}",
      initialDelayString = "${codeorbit.archive.poll-ms:5000}")
  void dispatch() {
    if (archives.configured()) archives.deliverOne();
    else archives.expire();
  }
}
