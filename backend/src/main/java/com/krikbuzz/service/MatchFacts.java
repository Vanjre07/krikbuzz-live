package com.krikbuzz.service;

import com.krikbuzz.simulator.CricketEngine;
import com.krikbuzz.simulator.CricketEngine.State;
import java.util.*;
import java.util.stream.Collectors;

/**
 * All numerical statements are calculated from a committed match snapshot.
 * The language model can select these statements but cannot change them.
 */
final class MatchFacts {

  record Delivery(
    int innings,
    int over,
    String batter,
    String bowler,
    int batterRuns,
    int extras,
    boolean legal,
    boolean wicket,
    String extraType
  ) {
    int runs() {
      return batterRuns + extras;
    }

    String notation() {
      return wicket
        ? "W (" + batter + ")"
        : extras > 0
          ? "WIDE".equals(extraType)
            ? "Wd"
            : "Nb"
          : Integer.toString(batterRuns);
    }
  }

  private record Totals(
    int runs,
    int wickets,
    int legal,
    int fours,
    int sixes,
    int extras
  ) {
    static Totals from(List<Delivery> deliveries) {
      return new Totals(
        deliveries.stream().mapToInt(Delivery::runs).sum(),
        (int) deliveries.stream().filter(Delivery::wicket).count(),
        (int) deliveries.stream().filter(Delivery::legal).count(),
        (int) deliveries
          .stream()
          .filter(b -> b.batterRuns == 4)
          .count(),
        (int) deliveries
          .stream()
          .filter(b -> b.batterRuns == 6)
          .count(),
        deliveries.stream().mapToInt(Delivery::extras).sum()
      );
    }
  }

  private record Player(
    String name,
    int runs,
    int balls,
    int fours,
    int sixes,
    int bowlingRuns,
    int bowlingBalls,
    int wickets,
    boolean bowled
  ) {}

  private final State state;
  private final List<Delivery> deliveries;
  private final Map<String, String> facts = new LinkedHashMap<>();
  private final List<Player> players;

  MatchFacts(State state, List<Delivery> deliveries) {
    this.state = state;
    this.deliveries = List.copyOf(deliveries);
    players = roster().stream().map(this::player).toList();
    build();
  }

  Map<String, String> catalog() {
    return Collections.unmodifiableMap(facts);
  }

  static List<String> roster() {
    return java.util.stream.Stream.concat(
      CricketEngine.INDIA.stream(),
      CricketEngine.AUSTRALIA.stream()
    ).toList();
  }

  static String playerId(String name) {
    return "player-" + name.toLowerCase(Locale.ROOT).replace(' ', '-');
  }

  String comparePlayers(List<String> names) {
    var selected = players
      .stream()
      .filter(p -> names.contains(p.name))
      .toList();
    if (selected.size() != 2) return "";
    Player a = selected.get(0),
      b = selected.get(1);
    String scoring =
      a.runs == b.runs
        ? "Both players have scored " + a.runs + " runs."
        : (a.runs > b.runs ? a.name : b.name) +
          " has scored " +
          Math.abs(a.runs - b.runs) +
          " more runs than the other player.";
    if (a.balls > 0 && b.balls > 0) {
      double ar = (a.runs * 100.0) / a.balls,
        br = (b.runs * 100.0) / b.balls;
      scoring +=
        " The respective strike rates are " +
        String.format(Locale.ROOT, "%.2f", ar) +
        " (" +
        a.name +
        ") and " +
        String.format(Locale.ROOT, "%.2f", br) +
        " (" +
        b.name +
        ").";
    }
    if (a.bowled && b.bowled) scoring +=
      " They have taken " +
      a.wickets +
      " and " +
      b.wickets +
      " wickets respectively; compare their economy and wickets together when judging bowling impact.";
    return scoring;
  }

  String leadingPlayerId(boolean bowling, String teamName) {
    return players
      .stream()
      .filter(
        p ->
          teamName.isEmpty() ||
          ("India".equals(teamName)
            ? CricketEngine.INDIA
            : CricketEngine.AUSTRALIA
          ).contains(p.name)
      )
      .filter(p -> bowling ? p.bowled : p.balls > 0 || p.runs > 0)
      .sorted(
        bowling
          ? Comparator.comparingInt(Player::wickets)
              .reversed()
              .thenComparingInt(Player::bowlingRuns)
          : Comparator.comparingInt(Player::runs)
              .reversed()
              .thenComparingInt(Player::balls)
      )
      .findFirst()
      .map(p -> playerId(p.name))
      .orElse("");
  }

  private List<Delivery> innings(int number) {
    return deliveries
      .stream()
      .filter(b -> b.innings == number)
      .toList();
  }

  private static String team(int innings) {
    return innings == 1 ? "India" : "Australia";
  }

  private static String rate(int runs, int balls) {
    return String.format(Locale.ROOT, "%.2f", CricketEngine.rate(runs, balls));
  }

  private Player player(String name) {
    var batting = deliveries
      .stream()
      .filter(b -> b.batter.equals(name))
      .toList();
    var bowling = deliveries
      .stream()
      .filter(b -> b.bowler.equals(name))
      .toList();
    Totals b = Totals.from(batting),
      o = Totals.from(bowling);
    int balls = (int) batting
      .stream()
      .filter(x -> x.legal || "NO_BALL".equals(x.extraType))
      .count();
    return new Player(
      name,
      batting.stream().mapToInt(Delivery::batterRuns).sum(),
      balls,
      b.fours,
      b.sixes,
      o.runs,
      o.legal,
      o.wickets,
      !bowling.isEmpty()
    );
  }

  private void build() {
    put(
      "score",
      state.battingTeam() +
        " are " +
        state.runs +
        "/" +
        state.wickets +
        " after " +
        CricketEngine.overs(state.legal) +
        " overs (innings " +
        state.innings +
        "), scoring at " +
        rate(state.runs, state.legal) +
        " runs per over."
    );
    put(
      "run-rate",
      "The current run rate is " +
        rate(state.runs, state.legal) +
        " runs per over, calculated from " +
        state.runs +
        " runs in " +
        state.legal +
        " legal balls."
    );
    put(
      "projection",
      state.legal == 0 || state.complete
        ? "There is no meaningful live run-rate projection for this innings."
        : "At the current scoring pace, a full 20 overs would yield approximately " +
            Math.round((state.runs * 120.0) / state.legal) +
            " runs, if wickets and the scoring pace allow the innings to continue."
    );
    put(
      "result",
      state.complete ? state.result + "." : "The match is still in progress."
    );
    put(
      "batters",
      state.complete
        ? "The innings has finished."
        : state.batting().get(state.striker) +
            " is on strike with " +
            state.batting().get(state.partner) +
            " at the other end."
    );
    put(
      "bowler",
      state.complete
        ? "The innings has finished."
        : state.bowler() + " is the current bowler."
    );
    put(
      "partnership",
      state.complete
        ? "The innings has finished."
        : "The current partnership between " +
            state.batting().get(state.striker) +
            " and " +
            state.batting().get(state.partner) +
            " is worth " +
            state.partnership +
            " runs."
    );
    for (int number = 1; number <= 2; number++) {
      final int n = number;
      var balls = innings(number);
      Totals total = Totals.from(balls);
      var suffix = "-" + team(number).toLowerCase(Locale.ROOT);
      put(
        "score" + suffix,
        number > state.innings
          ? team(number) + " have not started batting yet."
          : team(number) +
              " scored " +
              total.runs +
              "/" +
              total.wickets +
              " in " +
              CricketEngine.overs(total.legal) +
              " overs, with a run rate of " +
              rate(total.runs, total.legal) +
              "."
      );
      put(
        "boundaries" + suffix,
        team(number) +
          " have hit " +
          total.fours +
          " fours and " +
          total.sixes +
          " sixes."
      );
      put(
        "extras" + suffix,
        team(number) + " have received " + total.extras + " extras."
      );
      var teamPlayers = players
        .stream()
        .filter(p ->
          (n == 1 ? CricketEngine.INDIA : CricketEngine.AUSTRALIA).contains(
            p.name
          )
        )
        .toList();
      addLeaders(suffix, teamPlayers);
      Map<Integer, List<Delivery>> overs = new TreeMap<>(
        balls.stream().collect(Collectors.groupingBy(Delivery::over))
      );
      for (var item : overs.entrySet()) {
        put(
          "over-" + number + "-" + item.getKey(),
          describeOver(number, item.getKey(), item.getValue())
        );
      }
    }
    Totals all = Totals.from(deliveries);
    put(
      "boundaries",
      all.fours +
        " fours and " +
        all.sixes +
        " sixes have been hit in this match."
    );
    put("sixes", all.sixes + " sixes have been hit in this match.");
    put("fours", all.fours + " fours have been hit in this match.");
    put("extras", "There have been " + all.extras + " extras in the match.");
    put(
      "total-wickets",
      "There have been " +
        all.wickets +
        " wickets across both innings in this match."
    );
    put(
      "remaining",
      state.complete
        ? "The match is complete."
        : state.battingTeam() +
            " have " +
            (120 - state.legal) +
            " legal balls and " +
            quantity(10 - state.wickets, "wicket") +
            " remaining in the current innings."
    );
    int currentOver = state.legal / 6 + 1;
    put(
      "current-over",
      state.complete
        ? "The match is complete."
        : state.overDeliveries == 0
          ? "The next over is over " + currentOver + "; no delivery in it yet."
          : facts.get("over-" + state.innings + "-" + currentOver)
    );
    addLeaders("", players);
    players.forEach(p -> {
      put(playerId(p.name), describePlayer(p));
      put(
        "milestone-" + playerId(p.name),
        p.name +
          " has scored " +
          p.runs +
          " runs. " +
          (p.runs >= 50
            ? "The fifty has been reached."
            : 50 - p.runs + " more runs are needed for a fifty.") +
          " " +
          (p.runs >= 100
            ? "The century has been reached."
            : 100 - p.runs + " more runs are needed for a century.")
      );
    });
    recentFacts();
    chaseFacts();
  }

  private void addLeaders(String suffix, List<Player> selected) {
    var top = selected
      .stream()
      .filter(p -> p.balls > 0 || p.runs > 0)
      .sorted(
        Comparator.comparingInt(Player::runs)
          .reversed()
          .thenComparingInt(Player::balls)
      )
      .limit(3)
      .toList();
    put(
      "top-scorer" + suffix,
      top.isEmpty()
        ? "No batting statistics have been recorded for this scope yet."
        : "Leading scorers: " +
            top
              .stream()
              .map(p -> p.name + " " + p.runs + " (" + p.balls + " balls)")
              .collect(Collectors.joining(", ")) +
            "."
    );
    var bowlers = selected
      .stream()
      .filter(Player::bowled)
      .sorted(
        Comparator.comparingInt(Player::wickets)
          .reversed()
          .thenComparingInt(Player::bowlingRuns)
      )
      .limit(3)
      .toList();
    put(
      "top-bowler" + suffix,
      bowlers.isEmpty()
        ? "No bowling statistics have been recorded for this scope yet."
        : "Leading bowlers: " +
            bowlers
              .stream()
              .map(
                p ->
                  p.name +
                  " " +
                  p.wickets +
                  "/" +
                  p.bowlingRuns +
                  " from " +
                  CricketEngine.overs(p.bowlingBalls) +
                  " overs"
              )
              .collect(Collectors.joining(", ")) +
            "."
    );
    var expensive = selected
      .stream()
      .filter(Player::bowled)
      .max(Comparator.comparingInt(Player::bowlingRuns));
    put(
      "most-conceded" + suffix,
      expensive
        .map(
          p ->
            p.name +
            " has conceded the most runs (" +
            p.bowlingRuns +
            " in " +
            CricketEngine.overs(p.bowlingBalls) +
            " overs)."
        )
        .orElse("No bowler has delivered a ball in this scope yet.")
    );
  }

  private String describePlayer(Player p) {
    String batting =
      p.balls == 0 && p.runs == 0
        ? "has no recorded batting runs yet"
        : "has scored " +
          p.runs +
          " runs from " +
          p.balls +
          " balls (strike rate " +
          String.format(
            Locale.ROOT,
            "%.2f",
            p.balls == 0 ? 0.0 : (p.runs * 100.0) / p.balls
          ) +
          "), with " +
          p.fours +
          " fours and " +
          p.sixes +
          " sixes";
    String bowling = p.bowled
      ? "Bowling: " +
        quantity(p.wickets, "wicket") +
        " for " +
        p.bowlingRuns +
        " runs in " +
        CricketEngine.overs(p.bowlingBalls) +
        " overs (economy " +
        rate(p.bowlingRuns, p.bowlingBalls) +
        ")."
      : "No bowling deliveries recorded.";
    return p.name + " " + batting + ". " + bowling;
  }

  private String describeOver(int number, int over, List<Delivery> balls) {
    Totals t = Totals.from(balls);
    return (
      team(number) +
      " scored " +
      t.runs +
      " runs in over " +
      over +
      " (" +
      quantity(t.wickets, "wicket") +
      ", " +
      t.legal +
      " legal balls). Deliveries: " +
      balls.stream().map(Delivery::notation).collect(Collectors.joining(", ")) +
      "."
    );
  }

  private void recentFacts() {
    var current = innings(state.innings);
    var last = current.subList(Math.max(0, current.size() - 6), current.size());
    put(
      "recent",
      last.isEmpty()
        ? "No deliveries have been recorded in the current innings yet."
        : "Last " +
            last.size() +
            " deliveries: " +
            last
              .stream()
              .map(Delivery::notation)
              .collect(Collectors.joining(", ")) +
            ". " +
            Totals.from(last).runs +
            " runs and " +
            quantity(Totals.from(last).wickets, "wicket") +
            "."
    );
    if (current.isEmpty()) {
      put("momentum", "The current innings has only just started.");
      put("last-over", "No completed over in the current innings yet.");
    } else {
      int start = current.size(),
        legal = 0;
      while (start > 0 && legal < 12) if (current.get(--start).legal) legal++;
      Totals recent = Totals.from(current.subList(start, current.size()));
      put(
        "momentum",
        "In the most recent " +
          recent.legal +
          " legal balls, " +
          state.battingTeam() +
          " scored " +
          recent.runs +
          " runs and lost " +
          quantity(recent.wickets, "wicket") +
          ". " +
          "That stretch's run rate is " +
          rate(recent.runs, recent.legal) +
          " compared with the innings rate of " +
          rate(state.runs, state.legal) +
          "."
      );
      int completed = state.legal / 6;
      put(
        "last-over",
        completed == 0
          ? "No completed over in the current innings yet."
          : facts.get("over-" + state.innings + "-" + completed)
      );
    }
    var highest = deliveries
      .stream()
      .collect(Collectors.groupingBy(b -> b.innings + "-" + b.over))
      .entrySet()
      .stream()
      .max(Comparator.comparingInt(x -> Totals.from(x.getValue()).runs));
    put(
      "highest-over",
      highest
        .map(
          x -> "Highest-scoring over so far: " + facts.get("over-" + x.getKey())
        )
        .orElse("No over statistics are available yet.")
    );
    var latestWicket = current
      .stream()
      .filter(Delivery::wicket)
      .reduce((a, b) -> b);
    put(
      "latest-wicket",
      latestWicket
        .map(
          b ->
            b.batter +
            " was the most recent wicket, dismissed by " +
            b.bowler +
            " in over " +
            b.over +
            "."
        )
        .orElse("No wickets have fallen in the current innings.")
    );
  }

  private void chaseFacts() {
    if (state.complete) {
      put("chase", state.result + ".");
      put("advantage", "The match is complete. " + state.result + ".");
      return;
    }
    if (state.innings == 1) {
      put(
        "chase",
        "The first innings is underway; the chasing target and required rate have not yet been set."
      );
      put(
        "advantage",
        (state.wickets >= 7
          ? "Australia have put pressure on India's batting resources by taking " + quantity(state.wickets, "wicket") + ". "
          : "The first-innings position depends on India's scoring pace and wickets in hand. ") +
          state.battingTeam() +
          " have " +
          quantity(10 - state.wickets, "wicket") +
          " and " +
          (120 - state.legal) +
          " legal balls remaining to build a total. The required chase rate is not yet known."
      );
    } else {
      int need = Math.max(0, state.target - state.runs),
        left = Math.max(0, 120 - state.legal);
      double current = CricketEngine.rate(state.runs, state.legal),
        required = CricketEngine.rate(need, left);
      put(
        "chase",
        state.battingTeam() +
          " need " +
          need +
          " runs from " +
          left +
          " legal balls to reach " +
          state.target +
          ", with " +
          quantity(10 - state.wickets, "wicket") +
          " in hand. Required run rate: " +
          rate(need, left) +
          "; current run rate: " +
          rate(state.runs, state.legal) +
          "."
      );
      String assessment =
        state.legal == 0
          ? "The chase is just starting, so its scoring pace cannot yet be assessed."
          : current >= required
            ? "Australia have the scoring-rate advantage at present: their current pace meets or exceeds the required rate."
            : "India have the scoring-rate advantage at present. Australia need to increase their scoring pace to meet the required rate.";
      put(
        "advantage",
        assessment +
          " " +
          "Australia have " +
          quantity(10 - state.wickets, "wicket") +
          " in hand. The scoring-rate comparison and wicket situation are indicators of pressure, not a guaranteed result."
      );
    }
  }

  private void put(String id, String text) {
    if (text != null) facts.put(id, text);
  }

  private static String quantity(int value, String singular) {
    return value + " " + singular + (value == 1 ? "" : "s");
  }
}
