package com.krikbuzz.service;

import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Describes the configured simulation fixture using persisted metadata. */
@Service
public class FixtureFacts {

  private final JdbcTemplate db;

  public FixtureFacts(JdbcTemplate db) {
    this.db = db;
  }

  public Map<String, String> load(long cycle) {
    var facts = new LinkedHashMap<String, String>();
    var fixture = db.queryForMap(
      """
      select m.home,m.away,m.venue,m.series,m.format,m.overs_per_innings,
        c.toss_winner,c.toss_decision,
        to_char(c.started_at at time zone 'UTC', 'YYYY-MM-DD HH24:MI:SS') started
      from matches m join match_cycles c on c.match_id=m.id
      where m.id='demo' and c.cycle=?
      """,
      cycle
    );
    facts.put(
      "fixture",
      "This is simulated match #" +
        cycle +
        " between " +
        fixture.get("home") +
        " and " +
        fixture.get("away") +
        " in the " +
        fixture.get("series") +
        ", at " +
        fixture.get("venue") +
        "."
    );
    facts.put(
      "venue",
      "The configured venue for this simulated fixture is " +
        fixture.get("venue") +
        "."
    );
    facts.put(
      "format",
      "This is a " +
        fixture.get("format") +
        " demo with " +
        fixture.get("overs_per_innings") +
        " overs per innings, eleven players per team and six legal balls per over."
    );
    facts.put(
      "series",
      "The match is part of the " + fixture.get("series") + "."
    );
    facts.put(
      "start",
      "This simulated match cycle started at " +
        fixture.get("started") +
        " UTC."
    );
    facts.put(
      "toss",
      fixture.get("toss_winner") +
        " won the simulated toss and elected to " +
        ("BAT".equals(fixture.get("toss_decision")) ? "bat" : "bowl") +
        ". " +
        fixture.get("home") +
        " bat first and " +
        fixture.get("away") +
        " field first."
    );
    facts.put(
      "conditions",
      "Pitch behavior and weather are not separately simulated, so there is no observed pitch or weather report."
    );
    facts.put(
      "officials",
      "No individual umpires or match referee are assigned to this simulated fixture."
    );
    facts.put(
      "award",
      "An official Player of the Match award is not assigned in this simulation."
    );
    for (var team : db.queryForList(
      "select name,captain,vice_captain,coach,wicketkeeper from teams order by name"
    )) {
      String name = (String) team.get("name");
      String suffix = "-" + name.toLowerCase(Locale.ROOT);
      facts.put(
        "captain" + suffix,
        name + "'s captain for the demo fixture is " + team.get("captain") + "."
      );
      facts.put(
        "vice-captain" + suffix,
        name + "'s vice-captain is " + team.get("vice_captain") + "."
      );
      facts.put(
        "coach" + suffix,
        name + "'s configured demo coach is " + team.get("coach") + "."
      );
      facts.put(
        "keeper" + suffix,
        name + "'s wicketkeeper is " + team.get("wicketkeeper") + "."
      );
      var roster = db.queryForList(
        "select name,role from players where team=? order by position",
        name
      );
      facts.put(
        "xi" + suffix,
        name +
          "'s playing XI in batting order: " +
          roster
            .stream()
            .map(p -> p.get("name") + " (" + p.get("role") + ")")
            .collect(Collectors.joining(", ")) +
          "."
      );
      if (roster.size() >= 2) facts.put(
        "openers" + suffix,
        name +
          "'s opening batters are " +
          roster.get(0).get("name") +
          " and " +
          roster.get(1).get("name") +
          "."
      );
      for (String role : List.of("Batter", "Bowler", "All-rounder")) {
        String key = role.toLowerCase(Locale.ROOT);
        var names = roster
          .stream()
          .filter(p -> role.equals(p.get("role")))
          .map(p -> (String) p.get("name"))
          .toList();
        facts.put(
          "roster-" + key + suffix,
          name + "'s designated " + key + "s: " + String.join(", ", names) + "."
        );
      }
    }
    for (String key : List.of(
      "captain",
      "vice-captain",
      "coach",
      "keeper",
      "xi",
      "openers",
      "roster-batter",
      "roster-bowler",
      "roster-all-rounder"
    )) {
      facts.put(
        key,
        facts.get(key + "-india") + "\n\n" + facts.get(key + "-australia")
      );
    }
    facts.put(
      "fixture-overview",
      String.join(
        "\n\n",
        List.of(
          facts.get("fixture"),
          facts.get("format"),
          facts.get("toss"),
          facts.get("captain"),
          facts.get("vice-captain"),
          facts.get("coach"),
          facts.get("keeper"),
          facts.get("start")
        )
      )
    );
    var previous = db.queryForList(
      "select cycle,result from match_cycles where match_id='demo' and cycle<? and result is not null order by cycle desc limit 1",
      cycle
    );
    facts.put(
      "previous-match",
      previous.isEmpty()
        ? "No previous completed demo match is recorded yet."
        : "In simulated match #" +
            previous.get(0).get("cycle") +
            ", " +
            previous.get(0).get("result") +
            "."
    );
    return facts;
  }
}
