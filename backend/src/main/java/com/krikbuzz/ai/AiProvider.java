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
  private final String askModel;
  private final String thinkingLevel;
  private final Duration askTimeout;

  public AiProvider(
    ObjectMapper json,
    @Value("${AI_PROVIDER:gemini}") String provider,
    @Value("${AI_API_KEY:}") String key,
    @Value("${AI_MODEL:}") String model,
    @Value("${AI_BASE_URL:}") String base,
    @Value("${AI_TIMEOUT_MS:4000}") long timeout,
    AiBudget budget,
    @Value("${AI_ASK_MODEL:}") String askModel,
    @Value("${AI_ASK_THINKING_LEVEL:medium}") String thinkingLevel,
    @Value("${AI_ASK_TIMEOUT_MS:25000}") long askTimeout
  ) {
    this.json = json;
    this.provider = provider;
    this.key = key;
    this.model = model;
    this.base = base;
    this.timeout = Duration.ofMillis(timeout);
    this.budget = budget;
    this.askModel = askModel.isBlank() ? model : askModel;
    this.thinkingLevel = thinkingLevel;
    this.askTimeout = Duration.ofMillis(askTimeout);
    this.client = HttpClient.newBuilder().connectTimeout(this.timeout).build();
  }

  public boolean configured() {
    return !key.isBlank() && !model.isBlank();
  }

  public Optional<String> ask(String instruction, String input) {
    return ask(instruction, input, false, false, model, timeout);
  }

  public Optional<String> askBackground(String instruction, String input) {
    return ask(instruction, input, true, false, model, timeout);
  }

  public Optional<String> askBackground(
    String instruction,
    String input,
    Duration requestTimeout
  ) {
    return ask(instruction, input, true, false, model, requestTimeout);
  }

  public record MatchOutput(String text, String model) {}

  public Optional<MatchOutput> askMatch(String instruction, String input) {
    long started = System.nanoTime();
    boolean separateModel = !askModel.equals(model);
    Duration firstTimeout = separateModel
      ? Duration.ofMillis((askTimeout.toMillis() * 2) / 3)
      : askTimeout;
    var result = ask(instruction, input, false, true, askModel, firstTimeout);
    if (result.isPresent()) return Optional.of(
      new MatchOutput(result.get(), askModel)
    );
    if (!separateModel) return Optional.empty();
    // The total analysis time remains bounded, and every attempt uses the shared quota.
    Duration remaining = askTimeout.minus(
      Duration.ofNanos(System.nanoTime() - started)
    );
    if (remaining.toMillis() < 500) return Optional.empty();
    return ask(instruction, input, false, true, model, remaining).map(text ->
      new MatchOutput(text, model)
    );
  }

  private Optional<String> ask(
    String instruction,
    String input,
    boolean background,
    boolean matchAssistant,
    String selectedModel,
    Duration requestTimeout
  ) {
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
              ? "/models/" + selectedModel + ":generateContent"
              : "/chat/completions")
        )
      )
        .timeout(requestTimeout)
        .header("Content-Type", "application/json");
      Object body;
      if (gemini) {
        request.header("x-goog-api-key", key);
        Map<String, Object> generation = new HashMap<>();
        generation.put("temperature", matchAssistant ? 1.0 : 0.1);
        if (matchAssistant) {
          generation.put("responseMimeType", "application/json");
          generation.put("maxOutputTokens", 4096);
          if (
            selectedModel.startsWith("gemini-3") ||
            selectedModel.startsWith("gemini-4") ||
            selectedModel.equals("gemini-helium")
          ) {
            generation.put(
              "thinkingConfig",
              Map.of("thinkingLevel", thinkingLevel.toUpperCase(Locale.ROOT))
            );
          }
        }
        body = Map.of(
          "system_instruction",
          Map.of("parts", List.of(Map.of("text", instruction))),
          "contents",
          List.of(Map.of("parts", List.of(Map.of("text", input)))),
          "generationConfig",
          generation
        );
      } else {
        request.header("Authorization", "Bearer " + key);
        body = Map.of(
          "model",
          selectedModel,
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
        long seconds = response
          .headers()
          .firstValue("Retry-After")
          .map(value -> {
            try {
              return Long.parseLong(value);
            } catch (NumberFormatException ignored) {
              return 300L;
            }
          })
          .orElse(300L);
        budget.cooldown(
          Duration.ofSeconds(Math.max(60, Math.min(86400, seconds)))
        );
        org.slf4j.LoggerFactory.getLogger(AiProvider.class).warn(
          "AI provider rate limit reached; shared cooldown applied"
        );
        return Optional.empty();
      }
      if (response.statusCode() != 200) return Optional.empty();
      var tree = json.readTree(response.body());
      String answer;
      if (gemini) {
        var text = new StringBuilder();
        for (JsonNode part : tree.at("/candidates/0/content/parts")) {
          if (!part.path("thought").asBoolean(false)) text.append(
            part.path("text").asText("")
          );
        }
        answer = text.toString();
      } else answer = tree.at("/choices/0/message/content").asText();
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
