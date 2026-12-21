package com.krikbuzz.ai;

import com.fasterxml.jackson.databind.*;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AiProvider {

  private final String provider, key, model, base;
  private final Duration timeout;
  private final ObjectMapper json;
  private final HttpClient client;
  private final AiBudget budget;

  public AiProvider(
    ObjectMapper json,
    @Value("${AI_PROVIDER:gemini}") String provider,
    @Value("${AI_API_KEY:}") String key,
    @Value("${AI_MODEL:}") String model,
    @Value("${AI_BASE_URL:}") String base,
    @Value("${AI_TIMEOUT_MS:4000}") long timeout,
    AiBudget budget
  ) {
    this.json = json;
    this.provider = provider;
    this.key = key;
    this.model = model;
    this.base = base;
    this.timeout = Duration.ofMillis(timeout);
    this.budget = budget;
    this.client = HttpClient.newBuilder().connectTimeout(this.timeout).build();
  }

  public boolean configured() {
    return !key.isBlank() && !model.isBlank();
  }

  public Optional<String> ask(String instruction, String input) {
    return ask(instruction, input, false);
  }

  public Optional<String> askBackground(String instruction, String input) {
    return ask(instruction, input, true);
  }

  private Optional<String> ask(String instruction, String input, boolean background) {
    if (!configured()) return Optional.empty();
    if (!budget.acquire(background)) return Optional.empty();
    try {
      boolean gemini = provider.equalsIgnoreCase("gemini");
      String url = base.isBlank()
        ? gemini
          ? "https://generativelanguage.googleapis.com/v1beta"
          : provider.equalsIgnoreCase("groq")
            ? "https://api.groq.com/openai/v1"
            : "https://openrouter.ai/api/v1"
        : base;
      var request = HttpRequest.newBuilder(
        URI.create(
          url +
            (gemini
              ? "/models/" + model + ":generateContent"
              : "/chat/completions")
        )
      )
        .timeout(timeout)
        .header("Content-Type", "application/json");
      Object body;
      if (gemini) {
        request.header("x-goog-api-key", key);
        body = Map.of(
          "system_instruction",
          Map.of("parts", List.of(Map.of("text", instruction))),
          "contents",
          List.of(Map.of("parts", List.of(Map.of("text", input)))),
          "generationConfig",
          Map.of("temperature", 0.1)
        );
      } else {
        request.header("Authorization", "Bearer " + key);
        body = Map.of(
          "model",
          model,
          "messages",
          List.of(
            Map.of("role", "system", "content", instruction),
            Map.of("role", "user", "content", input)
          ),
          "temperature",
          0.1
        );
      }
      var response = client.send(
        request
          .POST(
            HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))
          )
          .build(),
        HttpResponse.BodyHandlers.ofString()
      );
      if (response.statusCode() == 429) {
        long seconds = response.headers().firstValue("Retry-After").map(value -> {
          try {
            return Long.parseLong(value);
          } catch (NumberFormatException ignored) {
            return 300L;
          }
        }).orElse(300L);
        budget.cooldown(Duration.ofSeconds(Math.max(60, Math.min(86400, seconds))));
        org.slf4j.LoggerFactory.getLogger(AiProvider.class).warn("AI provider rate limit reached; shared cooldown applied");
        return Optional.empty();
      }
      if (response.statusCode() != 200) return Optional.empty();
      var tree = json.readTree(response.body());
      String answer = gemini
        ? tree.at("/candidates/0/content/parts/0/text").asText()
        : tree.at("/choices/0/message/content").asText();
      return answer.isBlank() ? Optional.empty() : Optional.of(answer.trim());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return Optional.empty();
    } catch (Exception e) {
      return Optional.empty();
    }
  }

  public Optional<String> classify(
    String instruction,
    String input,
    String field,
    Set<String> allowed
  ) {
    return ask(
      instruction +
        " Return exactly one JSON object with the field " +
        field +
        " and one of these values: " +
        String.join(", ", allowed) +
        ".",
      input
    ).flatMap(value -> {
      try {
        JsonNode result = json.readTree(value);
        if (
          !result.isObject() ||
          result.size() != 1 ||
          !result.path(field).isTextual()
        ) return Optional.empty();
        String classification = result.get(field).asText();
        return allowed.contains(classification)
          ? Optional.of(classification)
          : Optional.empty();
      } catch (Exception ex) {
        return Optional.empty();
      }
    });
  }
}
