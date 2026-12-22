package com.krikbuzz.ai;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** A reusable rendering choice derived from an actual verified provider response. */
record CommentaryPattern(long evidenceSequence, int variant) {
  static String outcome(Map<?, ?> ball) {
    if (Boolean.TRUE.equals(ball.get("isWicket"))) return "W";
    if (((Number) ball.get("extras")).intValue() > 0) return ball
      .get("extraType")
      .toString();
    return ball.get("batterRuns").toString();
  }

  static List<String> variants(Map<?, ?> ball) {
    String batter = ball.get("batsman").toString();
    String bowler = ball.get("bowler").toString();
    String outcome = outcome(ball);
    if (outcome.equals("W")) return List.of(
      batter + " is dismissed by " + bowler + ".",
      "Wicket! " + bowler + " dismisses " + batter + "."
    );
    if (outcome.equals("WIDE") || outcome.equals("NO_BALL")) return List.of(
      bowler +
        " to " +
        batter +
        ": " +
        (outcome.equals("WIDE") ? "Wd" : "Nb") +
        ".",
      bowler + " delivers an extra to " + batter + "."
    );
    return List.of(
      bowler +
        " to " +
        batter +
        ": " +
        outcome +
        " run" +
        (outcome.equals("1") ? "" : "s") +
        ".",
      batter + " scores " + outcome + " off " + bowler + "."
    );
  }

  static Optional<CommentaryPattern> fromVerified(Map<?, ?> ball) {
    int variant = variants(ball).indexOf(ball.get("commentary"));
    if (variant < 0) return Optional.empty();
    return Optional.of(
      new CommentaryPattern(((Number) ball.get("seq")).longValue(), variant)
    );
  }

  String render(Map<?, ?> ball) {
    return variants(ball).get(variant);
  }
}
