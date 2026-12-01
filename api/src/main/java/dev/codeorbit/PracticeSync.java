package dev.codeorbit;

import java.io.IOException;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
class PracticeSync {
  final PracticeStore store;
  final ProviderCatalog adapters;

  PracticeSync(PracticeStore store, ProviderCatalog providers) {
    this.store = store;
    adapters = providers;
  }

  @PostMapping("/api/account/links/{id}/sync")
  void sync(@AuthenticationPrincipal SecurityConfiguration.Identity user, @PathVariable UUID id) {
    var link = store.link(user.owner(), id, false);
    var adapter = adapters.get(link.platform());
    if (adapter == null || adapter.capabilities().isEmpty())
      throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY);
    store.claim(user.owner(), id);
    try {
      store.save(user.owner(), id, adapter.fetch(link.handle()));
    } catch (IOException | IllegalArgumentException | tools.jackson.core.JacksonException ex) {
      store.failed(user.owner(), id);
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
    }
  }
}
