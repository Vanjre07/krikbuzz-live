package com.krikbuzz.ai;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.simulator.CricketEngine;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CommentaryPatternTest {

  @Test
  void rejectsIncompleteOrInvalidIndividualSelections() {
    assertTrue(
      CommentaryBatchWorker.validChoices(java.util.List.of(0, 1, 1), 3)
    );
    assertFalse(CommentaryBatchWorker.validChoices(java.util.List.of(0, 1), 3));
    assertFalse(
      CommentaryBatchWorker.validChoices(java.util.List.of(0, 2, 1), 3)
    );
    assertFalse(
      CommentaryBatchWorker.validChoices(java.util.List.of(0, "1", 1), 3)
    );
  }

  @Test
  void everyOutcomeCanReuseVerifiedWordingWithNewBallFacts() {
    ObjectMapper json = new ObjectMapper();
    for (var outcome : CricketEngine.Outcome.values()) {
      var first = new CricketEngine.State();
      Map original = json.convertValue(
        CricketEngine.deliver(first, outcome),
        Map.class
      );
      for (String variant : CommentaryPattern.variants(original)) {
        original.put("commentary", variant);
        var pattern = CommentaryPattern.fromVerified(original).orElseThrow();
        Map next = new java.util.HashMap(original);
        next.put("batsman", "David Warner");
        next.put("bowler", "Jasprit Bumrah");
        assertTrue(pattern.render(next).contains("David Warner"));
        assertTrue(pattern.render(next).contains("Jasprit Bumrah"));
        assertFalse(
          pattern.render(next).contains(original.get("batsman").toString())
        );
        assertEquals(1, pattern.evidenceSequence());
      }
      original.put("commentary", "A fabricated world record of 999 runs");
      assertTrue(CommentaryPattern.fromVerified(original).isEmpty());
    }
  }
}
