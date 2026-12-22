package com.krikbuzz.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.ai.AiProvider;
import com.krikbuzz.simulator.CricketEngine;
import com.krikbuzz.simulator.CricketEngine.Outcome;
import com.krikbuzz.simulator.CricketEngine.State;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class MatchAssistantTest {

  private record Fixture(State state, List<MatchFacts.Delivery> rows) {}

  private Fixture chase() {
    State state = new State();
    List<MatchFacts.Delivery> rows = new ArrayList<>();
    for (int i = 0; i < 6; i++) add(
      rows,
      CricketEngine.deliver(state, Outcome.SIX)
    );
    state.nextInnings();
    for (int i = 0; i < 12; i++) add(
      rows,
      CricketEngine.deliver(state, Outcome.DOT)
    );
    return new Fixture(state, rows);
  }

  private void add(List<MatchFacts.Delivery> rows, CricketEngine.Ball ball) {
    rows.add(
      new MatchFacts.Delivery(
        ball.innings(),
        ball.over(),
        ball.batsman(),
        ball.bowler(),
        ball.batterRuns(),
        ball.extras(),
        ball.isLegal(),
        ball.isWicket(),
        ball.extraType()
      )
    );
  }

  private MatchAssistant assistant(Fixture fixture, AiProvider ai) {
    MatchService matches = mock(MatchService.class);
    JdbcTemplate db = mock(JdbcTemplate.class);
    when(matches.state()).thenReturn(fixture.state);
    doReturn(fixture.rows)
      .when(db)
      .query(
        anyString(),
        org.mockito.ArgumentMatchers.<RowMapper<MatchFacts.Delivery>>any(),
        eq(fixture.state.cycle),
        eq(fixture.state.seq)
      );
    FixtureFacts fixtureFacts = mock(FixtureFacts.class);
    when(fixtureFacts.load(anyLong())).thenReturn(Map.of());
    return new MatchAssistant(
      matches,
      db,
      ai,
      new ObjectMapper(),
      fixtureFacts
    );
  }

  @Test
  void givesGroundedChaseAnalysisWithoutProvider() {
    var fixture = chase();
    AiProvider ai = mock(AiProvider.class);
    var answer = assistant(fixture, ai).answer(
      "Who has the advantage and why?",
      List.of()
    );
    assertTrue(answer.answer().contains("need to increase their scoring pace"));
    assertTrue(answer.answer().contains("37 runs from 108 legal balls"));
    assertTrue(answer.answer().contains("2.06"));
    assertTrue(answer.answer().contains("10 wickets"));
    assertEquals(fixture.state.seq, answer.asOfSeq());
    assertEquals("match-data", answer.source());
    verify(ai).configured();
    verifyNoMoreInteractions(ai);
  }

  @Test
  void retainsPlayerContextAndComputesMilestonesFromFactualData() {
    var fixture = chase();
    var assistant = assistant(fixture, mock(AiProvider.class));
    var follow = assistant.answer(
      "How many balls did he face?",
      List.of("How many runs did Rohit Sharma score?")
    );
    assertTrue(
      follow.answer().contains("Rohit Sharma has scored 36 runs from 6 balls")
    );
    var milestone = assistant.answer(
      "How far is Rohit Sharma from his fifty?",
      List.of()
    );
    assertTrue(
      milestone.answer().contains("14 more runs are needed for a fifty")
    );
    var winner = assistant.answer(
      "Which over produced the most runs?",
      List.of()
    );
    assertTrue(winner.answer().contains("India scored 36 runs in over 1"));
    assertFalse(winner.answer().contains("Leading scorers"));
    var unknown = assistant.answer(
      "How many runs has Smith scored?",
      List.of()
    );
    assertTrue(unknown.answer().contains("do not have statistics"));
  }

  @Test
  void reasoningSelectsOnlyKnownFactsAndRejectsInventedNumbers() {
    var fixture = chase();
    AiProvider ai = mock(AiProvider.class);
    when(ai.configured()).thenReturn(true);
    when(ai.askMatch(anyString(), anyString())).thenReturn(
      Optional.of(
        new AiProvider.MatchOutput(
          "{\"factIds\":[\"top-scorer-india\",\"highest-over\"]}",
          "gemini-3.8-flash"
        )
      )
    );
    var service = assistant(fixture, ai);
    var selected = service.answer(
      "What is the key factor in this matchup?",
      List.of()
    );
    assertEquals("ai+match-data", selected.source());
    assertEquals("gemini-3.8-flash", selected.model());
    assertTrue(selected.answer().contains("Rohit Sharma 36 (6 balls)"));
    assertTrue(selected.answer().contains("Highest-scoring over"));

    when(ai.askMatch(anyString(), anyString())).thenReturn(
      Optional.of(
        new AiProvider.MatchOutput(
          "{\"factIds\":[\"invented-player-999\"]}",
          "gemini-3.8-flash"
        )
      )
    );
    var fallback = service.answer("Who has the advantage and why?", List.of());
    assertEquals("match-data", fallback.source());
    assertTrue(fallback.answer().contains("37 runs from 108 legal balls"));
    assertFalse(fallback.answer().contains("999"));
  }
}
