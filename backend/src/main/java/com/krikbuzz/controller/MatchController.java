package com.krikbuzz.controller;

import com.krikbuzz.service.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class MatchController {

  private final MatchService matches;
  private final FanService fans;

  public MatchController(MatchService matches, FanService fans) {
    this.matches = matches;
    this.fans = fans;
  }

  @GetMapping("/health")
  Object health() {
    return Map.of("status", "ok");
  }

  @GetMapping("/matches")
  Object list() {
    return List.of(matches.snapshot());
  }

  @GetMapping("/matches/{id}")
  Object match(@PathVariable String id) {
    matches.check(id);
    return matches.snapshot();
  }

  @GetMapping("/matches/{id}/balls")
  Object balls(
    @PathVariable String id,
    @RequestParam(defaultValue = "0") long since
  ) {
    matches.check(id);
    return Map.of("balls", matches.balls(since));
  }

  @GetMapping("/matches/{id}/recent")
  Object recent(@PathVariable String id) {
    matches.check(id);
    return Map.of("balls", matches.recent());
  }

  @GetMapping("/matches/{id}/scorecard")
  Object scorecard(@PathVariable String id) {
    matches.check(id);
    return matches.scorecard();
  }

  @GetMapping("/matches/{id}/statistics")
  Object statistics(@PathVariable String id) {
    return scorecard(id);
  }

  @GetMapping("/matches/{id}/summary")
  Object summary(@PathVariable String id) {
    matches.check(id);
    return matches.summaries();
  }

  @GetMapping("/matches/{id}/leaderboard")
  Object leaderboard(@PathVariable String id) {
    matches.check(id);
    return matches.leaderboard(matches.state().cycle);
  }

  record Prediction(
    @Min(1) @Max(2) int innings,
    @Min(1) @Max(20) int over,
    @NotBlank String bucket
  ) {}

  @PostMapping("/matches/{id}/predictions")
  Object predict(
    @PathVariable String id,
    @AuthenticationPrincipal Jwt jwt,
    @Valid @RequestBody Prediction p
  ) {
    matches.check(id);
    return matches.predict(uid(jwt), p.innings, p.over, p.bucket);
  }

  @GetMapping("/matches/{id}/predictions/me")
  Object mine(@PathVariable String id, @AuthenticationPrincipal Jwt jwt) {
    matches.check(id);
    return matches.myPredictions(uid(jwt));
  }

  record Chat(@NotBlank @Size(max = 300) String text) {}

  @PostMapping("/matches/{id}/chat")
  Object chat(
    @PathVariable String id,
    @AuthenticationPrincipal Jwt jwt,
    @Valid @RequestBody Chat c
  ) {
    matches.check(id);
    return fans.chat(uid(jwt), c.text.trim());
  }

  @GetMapping("/matches/{id}/chat")
  Object chatHistory(@PathVariable String id) {
    matches.check(id);
    return fans.history();
  }

  record Question(
    @NotBlank @Size(max = 500) String question,
    @Size(max = 4) List<@NotBlank @Size(max = 500) String> history
  ) {}

  @PostMapping("/matches/{id}/ask")
  Object ask(
    @PathVariable String id,
    @Valid @RequestBody Question q,
    @AuthenticationPrincipal Jwt jwt,
    HttpServletRequest request
  ) {
    matches.check(id);
    return fans.ask(
      q.question,
      q.history,
      jwt == null ? request.getRemoteAddr() : jwt.getSubject()
    );
  }

  @PostMapping("/matches/{id}/simulate")
  Object simulate(@PathVariable String id) {
    matches.check(id);
    return matches.manual();
  }

  private long uid(Jwt jwt) {
    return Long.parseLong(jwt.getSubject());
  }
}
