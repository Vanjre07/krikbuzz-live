package com.krikbuzz.ai;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AiProviderTest {

  @Test
  void reasoningModelFallsBackWithinTheSameBudgetAndReportsActualModel() throws Exception {
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    var paths = new ArrayList<String>();
    server.createContext("/", request -> {
      paths.add(request.getRequestURI().getPath());
      int status = request
        .getRequestURI()
        .getPath()
        .contains("gemini-3.8-flash")
        ? 503
        : 200;
      byte[] body = (
        status == 503
          ? "{}"
          : "{\"candidates\":[{\"content\":{\"parts\":[{\"thought\":true,\"text\":\"internal\"},{\"text\":\"{\\\"factIds\\\":[\\\"score\\\"]}\"}]}}]}"
      ).getBytes(StandardCharsets.UTF_8);
      request.sendResponseHeaders(status, body.length);
      try (var output = request.getResponseBody()) {
        output.write(body);
      }
    });
    server.start();
    try {
      AiBudget budget = mock(AiBudget.class);
      when(budget.acquire(false)).thenReturn(true);
      var provider = new AiProvider(
        new ObjectMapper(),
        "gemini",
        "unit-test",
        "gemini-3.1-flash-lite",
        "http://127.0.0.1:" + server.getAddress().getPort(),
        5000,
        budget,
        "gemini-3.8-flash",
        "medium",
        10000
      );
      var response = provider
        .askMatch("Select evidence", "Which team leads?")
        .orElseThrow();
      assertEquals("gemini-3.1-flash-lite", response.model());
      assertEquals("{\"factIds\":[\"score\"]}", response.text());
      assertEquals(2, paths.size());
      verify(budget, times(2)).acquire(false);
    } finally {
      server.stop(0);
    }
  }

  @Test
  void structuredClassificationRejectsInvalidJsonAndUnknownValues() {
    AiProvider provider = spy(
      new AiProvider(
        new ObjectMapper(),
        "gemini",
        "",
        "",
        "",
        100,
        mock(AiBudget.class),
        "",
        "medium",
        100
      )
    );
    Set<String> allowed = Set.of("ALLOW", "REJECT");
    doReturn(Optional.of("{\"decision\":\"ALLOW\"}"))
      .when(provider)
      .ask(anyString(), anyString());
    assertEquals(
      Optional.of("ALLOW"),
      provider.classify("moderate", "message", "decision", allowed)
    );
    doReturn(Optional.of("{\"decision\":\"ALLOW\",\"extra\":true}"))
      .when(provider)
      .ask(anyString(), anyString());
    assertTrue(
      provider.classify("moderate", "message", "decision", allowed).isEmpty()
    );
    doReturn(Optional.of("ALLOW")).when(provider).ask(anyString(), anyString());
    assertTrue(
      provider.classify("moderate", "message", "decision", allowed).isEmpty()
    );
    doReturn(Optional.of("{\"decision\":\"UNKNOWN\"}"))
      .when(provider)
      .ask(anyString(), anyString());
    assertTrue(
      provider.classify("moderate", "message", "decision", allowed).isEmpty()
    );
  }
}
