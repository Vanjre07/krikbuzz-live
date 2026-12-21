package com.krikbuzz.ai;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AiProviderTest {

  @Test
  void structuredClassificationRejectsInvalidJsonAndUnknownValues() {
    AiProvider provider = spy(
      new AiProvider(new ObjectMapper(), "gemini", "", "", "", 100, mock(AiBudget.class))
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
