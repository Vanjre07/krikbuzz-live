package com.krikbuzz.controller;

import com.krikbuzz.service.PushService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/push")
public class PushController {

  private final PushService push;

  public PushController(PushService push) {
    this.push = push;
  }

  record Keys(
    @NotBlank @Size(max = 200) String p256dh,
    @NotBlank @Size(max = 100) String auth
  ) {}

  record Subscription(
    @NotBlank @Size(max = 2048) String endpoint,
    @NotNull @Valid Keys keys
  ) {}

  record Endpoint(@NotBlank @Size(max = 2048) String endpoint) {}

  @GetMapping("/key")
  Object key() {
    return push.key();
  }

  @PostMapping("/subscriptions")
  Object subscribe(
    @AuthenticationPrincipal Jwt jwt,
    @Valid @RequestBody Subscription s
  ) {
    push.subscribe(
      Long.parseLong(jwt.getSubject()),
      s.endpoint,
      s.keys.p256dh,
      s.keys.auth
    );
    return Map.of("status", "subscribed");
  }

  @DeleteMapping("/subscriptions")
  Object remove(
    @AuthenticationPrincipal Jwt jwt,
    @Valid @RequestBody Endpoint s
  ) {
    push.remove(Long.parseLong(jwt.getSubject()), s.endpoint);
    return Map.of("status", "removed");
  }
}
