package com.krikbuzz.simulator;

import static com.krikbuzz.simulator.CricketEngine.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class CricketEngineTest {

  @Test
  void extrasDoNotCountAndFreeHitProtectsWicket() {
    var s = new State();
    var wide = deliver(s, Outcome.WIDE);
    assertFalse(wide.isLegal());
    assertEquals(1, s.runs);
    assertEquals(0, s.legal);
    deliver(s, Outcome.NO_BALL);
    assertEquals(2, s.runs);
    assertEquals(0, s.legal);
    var free = deliver(s, Outcome.WICKET);
    assertFalse(free.isWicket());
    assertEquals(1, s.legal);
  }

  @Test
  void oddRunsAndOverChangeStrike() {
    var s = new State();
    deliver(s, Outcome.ONE);
    assertEquals(1, s.striker);
    for (int i = 0; i < 5; i++) deliver(s, Outcome.DOT);
    assertEquals(0, s.striker);
    assertEquals("1.0", overs(s.legal));
    assertEquals(1, rate(s.runs, s.legal));
    assertEquals(1, s.previousOverRuns);
  }

  @Test
  void wicketsEndInningsAndSequenceSurvivesNewCycle() {
    var s = new State();
    Ball b = null;
    for (int i = 0; i < 10; i++) b = deliver(s, Outcome.WICKET);
    assertTrue(b.inningsCompleted());
    assertEquals(10, s.wickets);
    assertEquals(10, s.seq);
    s.nextInnings();
    assertEquals(1, s.target);
    assertTrue(deliver(s, Outcome.ONE).inningsCompleted());
    s.complete = true;
    s.restart();
    assertEquals(2, s.cycle);
    assertEquals(12, deliver(s, Outcome.DOT).seq());
  }

  @Test
  void fullInningsAndBowlerRotation() {
    var s = new State();
    var counts = new java.util.HashMap<String, Integer>();
    Ball b = null;
    for (int i = 0; i < 120; i++) {
      b = deliver(s, Outcome.DOT);
      counts.merge(b.bowler(), 1, Integer::sum);
    }
    assertTrue(b.inningsCompleted());
    assertEquals("20.0", overs(s.legal));
    assertEquals(5, counts.size());
    assertTrue(
      counts
        .values()
        .stream()
        .allMatch(x -> x == 24)
    );
  }

  @Test
  void allNinePredictionScores() {
    int[][] expected = {
      { 10, 3, 0 },
      { 3, 10, 3 },
      { 0, 3, 10 },
    };
    var buckets = java.util.List.of("0-5", "6-10", "11+");
    int[] actual = { 2, 8, 11 };
    for (int p = 0; p < 3; p++) for (int a = 0; a < 3; a++) assertEquals(
      expected[p][a],
      points(buckets.get(p), actual[a])
    );
  }
}
