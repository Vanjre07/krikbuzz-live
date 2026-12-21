package com.krikbuzz.simulator;

import java.time.Instant;
import java.util.*;

public final class CricketEngine {

  public static final List<String> INDIA = List.of(
    "Rohit Sharma",
    "Shubman Gill",
    "Virat Kohli",
    "Suryakumar Yadav",
    "Rishabh Pant",
    "Hardik Pandya",
    "Ravindra Jadeja",
    "Axar Patel",
    "Kuldeep Yadav",
    "Jasprit Bumrah",
    "Arshdeep Singh"
  );
  public static final List<String> AUSTRALIA = List.of(
    "Travis Head",
    "David Warner",
    "Mitchell Marsh",
    "Glenn Maxwell",
    "Josh Inglis",
    "Marcus Stoinis",
    "Tim David",
    "Pat Cummins",
    "Mitchell Starc",
    "Adam Zampa",
    "Josh Hazlewood"
  );

  public enum Outcome {
    DOT(0, 0, false),
    ONE(1, 0, false),
    TWO(2, 0, false),
    THREE(3, 0, false),
    FOUR(4, 0, false),
    SIX(6, 0, false),
    WICKET(0, 0, true),
    WIDE(0, 1, false),
    NO_BALL(0, 1, false);

    public final int batter, extras;
    public final boolean wicket;

    Outcome(int batter, int extras, boolean wicket) {
      this.batter = batter;
      this.extras = extras;
      this.wicket = wicket;
    }
  }

  public static class State {

    public long cycle = 1,
      seq = 0;
    public int innings = 1,
      runs = 0,
      wickets = 0,
      legal = 0,
      striker = 0,
      partner = 1,
      next = 2,
      target = 0,
      overRuns = 0,
      overDeliveries = 0,
      partnership = 0,
      previousOverRuns = 0;
    public boolean complete = false,
      freeHit = false;
    public String result = "";
    public List<String> recent = new ArrayList<>();

    public List<String> batting() {
      return innings == 1 ? INDIA : AUSTRALIA;
    }

    public List<String> bowling() {
      return innings == 1 ? AUSTRALIA : INDIA;
    }

    public String battingTeam() {
      return innings == 1 ? "India" : "Australia";
    }

    public String bowler() {
      return bowling().get(6 + ((legal / 6) % 5));
    }

    public int eligibleOver() {
      return legal / 6 + (overDeliveries == 0 ? 1 : 2);
    }

    public void nextInnings() {
      target = runs + 1;
      innings = 2;
      reset();
    }

    private void reset() {
      runs = 0;
      wickets = 0;
      legal = 0;
      striker = 0;
      partner = 1;
      next = 2;
      overRuns = 0;
      overDeliveries = 0;
      partnership = 0;
      previousOverRuns = 0;
      freeHit = false;
      recent.clear();
    }

    public void restart() {
      cycle++;
      innings = 1;
      target = 0;
      result = "";
      complete = false;
      reset();
    }
  }

  public record Ball(
    String type,
    long seq,
    String matchId,
    long matchCycle,
    int innings,
    int over,
    int ball,
    String batsman,
    String nonStriker,
    String bowler,
    int runs,
    int batterRuns,
    int extras,
    String extraType,
    boolean isWicket,
    boolean isLegal,
    int totalRuns,
    int totalWickets,
    int legalBallCount,
    String overs,
    double runRate,
    String timestamp,
    String commentary,
    boolean overCompleted,
    boolean inningsCompleted
  ) {}

  public static Ball deliver(State s, Outcome outcome) {
    if (
      s.complete || s.legal >= 120 || s.wickets >= 10
    ) throw new IllegalStateException("Innings ended");
    if (s.freeHit && outcome == Outcome.WICKET) outcome = Outcome.DOT;
    String batter = s.batting().get(s.striker),
      partner = s.batting().get(s.partner),
      bowler = s.bowler();
    int over = s.legal / 6 + 1,
      ball = (s.legal % 6) + 1;
    boolean legal = outcome.extras == 0;
    if (legal) {
      s.legal++;
      s.freeHit = false;
    } else if (outcome == Outcome.NO_BALL) s.freeHit = true;
    int runs = outcome.batter + outcome.extras;
    s.runs += runs;
    s.overRuns += runs;
    s.overDeliveries++;
    s.partnership += runs;
    if (outcome.wicket) {
      s.wickets++;
      s.partnership = 0;
      if (s.next < 11) s.striker = s.next++;
    }
    if (outcome.batter % 2 == 1) swap(s);
    boolean overCompleted = legal && s.legal % 6 == 0;
    if (overCompleted) {
      swap(s);
      s.previousOverRuns = s.overRuns;
      s.overRuns = 0;
      s.overDeliveries = 0;
    }
    boolean ended =
      s.legal == 120 ||
      s.wickets == 10 ||
      (s.innings == 2 && s.runs >= s.target);
    String notation = outcome.wicket
      ? "W"
      : outcome.extras > 0
        ? outcome == Outcome.WIDE
          ? "Wd"
          : "Nb"
        : String.valueOf(outcome.batter);
    s.recent.add(notation);
    if (s.recent.size() > 6) s.recent.remove(0);
    String commentary = outcome.wicket
      ? batter + " is dismissed by " + bowler + "."
      : bowler +
        " to " +
        batter +
        ": " +
        (outcome.extras > 0
          ? notation
          : outcome.batter + " run" + (runs == 1 ? "" : "s")) +
        ".";
    return new Ball(
      "ball",
      ++s.seq,
      "demo",
      s.cycle,
      s.innings,
      over,
      ball,
      batter,
      partner,
      bowler,
      runs,
      outcome.batter,
      outcome.extras,
      outcome.extras == 0 ? "" : outcome.name(),
      outcome.wicket,
      legal,
      s.runs,
      s.wickets,
      s.legal,
      overs(s.legal),
      rate(s.runs, s.legal),
      Instant.now().toString(),
      commentary,
      overCompleted,
      ended
    );
  }

  private static void swap(State s) {
    int old = s.striker;
    s.striker = s.partner;
    s.partner = old;
  }

  public static String overs(int legal) {
    return legal / 6 + "." + (legal % 6);
  }

  public static double rate(int runs, int legal) {
    return legal == 0 ? 0 : Math.round((runs * 600.0) / legal) / 100.0;
  }

  public static String bucket(int runs) {
    return runs <= 5 ? "0-5" : runs <= 10 ? "6-10" : "11+";
  }

  public static int points(String predicted, int actual) {
    var buckets = List.of("0-5", "6-10", "11+");
    int difference = Math.abs(
      buckets.indexOf(predicted) - buckets.indexOf(bucket(actual))
    );
    return difference == 0 ? 10 : difference == 1 ? 3 : 0;
  }

  private CricketEngine() {}
}
