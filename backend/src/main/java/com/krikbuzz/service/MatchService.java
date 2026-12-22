package com.krikbuzz.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.simulator.CricketEngine;
import com.krikbuzz.simulator.CricketEngine.*;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MatchService {

  private final JdbcTemplate db;
  private final ObjectMapper json;
  private final long interval;
  private final org.springframework.data.redis.core.StringRedisTemplate redis;
  private final boolean enabled;
  private final int[] weights;

  public MatchService(
    JdbcTemplate db,
    ObjectMapper json,
    org.springframework.data.redis.core.StringRedisTemplate redis,
    @Value("${SIMULATOR_INTERVAL_MS:2500}") long interval,
    @Value("${SIMULATOR_ENABLED:true}") boolean enabled,
    @Value("${SIMULATOR_WEIGHTS:35,30,9,2,13,5,4,1,1}") String weights
  ) {
    this.db = db;
    this.json = json;
    this.redis = redis;
    this.interval = Math.max(100, Math.min(2850, interval));
    this.enabled = enabled;
    this.weights = Arrays.stream(weights.split(","))
      .mapToInt(Integer::parseInt)
      .toArray();
    if (
      this.weights.length != Outcome.values().length ||
      Arrays.stream(this.weights).anyMatch(w -> w < 0) ||
      Arrays.stream(this.weights).sum() == 0
    ) throw new IllegalArgumentException("Invalid simulator weights");
  }

  public String encode(Object value) {
    try {
      return json.writeValueAsString(value);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  public <T> T decode(String value, Class<T> type) {
    try {
      return json.readValue(value, type);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  public void check(String id) {
    if (!"demo".equals(id)) throw new ResponseStatusException(
      HttpStatus.NOT_FOUND,
      "Match not found"
    );
  }

  public State state() {
    return read(false);
  }

  private State read(boolean locked) {
    String value = db.queryForObject(
      "select state from matches where id='demo'" +
        (locked ? " for update" : ""),
      String.class
    );
    return value == null ? new State() : decode(value, State.class);
  }

  @Scheduled(fixedDelay = 150)
  @Transactional
  public void tick() {
    if (enabled) simulate(false);
  }

  @Transactional
  public Ball manual() {
    return simulate(true);
  }

  private Ball simulate(boolean force) {
    State s = read(true);
    if (
      !force &&
      !Boolean.TRUE.equals(
        db.queryForObject(
          "select next_tick<=now() from matches where id='demo'",
          Boolean.class
        )
      )
    ) return null;
    if (s.complete) {
      s.restart();
      event("match_started", Map.of("cycle", s.cycle));
    }
    db.update(
      "insert into match_cycles(match_id,cycle,toss_winner,toss_decision) values('demo',?,?,?) on conflict do nothing",
      s.cycle,
      s.cycle % 2 == 1 ? "India" : "Australia",
      s.cycle % 2 == 1 ? "BAT" : "BOWL"
    );
    db.update(
      "insert into innings(match_id,cycle,number,team,runs,wickets,legal) values('demo',?,?,?,0,0,0) on conflict do nothing",
      s.cycle,
      s.innings,
      s.battingTeam()
    );
    int overRuns = s.overRuns,
      before = s.overDeliveries;
    Ball ball = CricketEngine.deliver(s, randomOutcome());
    db.update(
      "insert into balls(match_id,seq,cycle,innings,over_number,ball_number,striker,partner,bowler,batter_runs,extras,legal,wicket,payload,commentary) values('demo',?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
      ball.seq(),
      s.cycle,
      s.innings,
      ball.over(),
      ball.ball(),
      ball.batsman(),
      ball.nonStriker(),
      ball.bowler(),
      ball.batterRuns(),
      ball.extras(),
      ball.isLegal(),
      ball.isWicket(),
      encode(ball),
      ball.commentary()
    );
    db.update(
      "update innings set runs=?,wickets=?,legal=? where match_id='demo' and cycle=? and number=?",
      s.runs,
      s.wickets,
      s.legal,
      s.cycle,
      s.innings
    );
    event("ball", ball);
    if (before == 0) event(
      "prediction_locked",
      Map.of("innings", s.innings, "over", ball.over())
    );
    if (ball.isWicket()) event("wicket", ball);
    if (ball.overCompleted()) {
      int actual = overRuns + ball.runs();
      settle(s, ball.over(), actual);
      event(
        "over_completed",
        Map.of("innings", s.innings, "over", ball.over(), "runs", actual)
      );
    }
    if (ball.inningsCompleted()) {
      db.update(
        "update predictions set voided=true where match_id='demo' and match_cycle=? and innings=? and points is null",
        s.cycle,
        s.innings
      );
      event(
        "innings_completed",
        Map.of("innings", s.innings, "runs", s.runs, "wickets", s.wickets)
      );
      summary(s);
      if (s.innings == 1) s.nextInnings();
      else {
        s.complete = true;
        s.result =
          s.runs >= s.target
            ? "Australia won by " + (10 - s.wickets) + " wickets"
            : s.runs == s.target - 1
              ? "Match tied"
              : "India won by " + (s.target - 1 - s.runs) + " runs";
        db.update(
          "update match_cycles set result=? where match_id='demo' and cycle=?",
          s.result,
          s.cycle
        );
        event("match_completed", Map.of("result", s.result));
      }
    }
    db.update(
      "update matches set state=?,seq=?,next_tick=now()+(? * interval '1 millisecond') where id='demo'",
      encode(s),
      s.seq,
      interval
    );
    return ball;
  }

  private Outcome randomOutcome() {
    int draw = ThreadLocalRandom.current().nextInt(
      Arrays.stream(weights).sum()
    );
    for (int i = 0; i < weights.length; i++) {
      draw -= weights[i];
      if (draw < 0) return Outcome.values()[i];
    }
    throw new IllegalStateException();
  }

  private void settle(State s, int over, int actual) {
    db.update(
      "update predictions set actual=?,points=case when bucket=? then 10 when bucket='6-10' or ?='6-10' then 3 else 0 end where match_id='demo' and match_cycle=? and innings=? and over_number=? and points is null and not voided",
      actual,
      CricketEngine.bucket(actual),
      CricketEngine.bucket(actual),
      s.cycle,
      s.innings,
      over
    );
    event("leaderboard", Map.of("rankings", leaderboard(s.cycle)));
  }

  private void summary(State s) {
    var batting = db.queryForList(
      "select striker as name,sum(batter_runs) as runs from balls where match_id='demo' and cycle=? and innings=? group by striker order by runs desc,name limit 1",
      s.cycle,
      s.innings
    );
    var bowling = db.queryForList(
      "select bowler as name,count(*) filter(where wicket) as wickets from balls where match_id='demo' and cycle=? and innings=? group by bowler order by wickets desc,name limit 1",
      s.cycle,
      s.innings
    );
    var highlights = List.of(
      s.battingTeam() + " scored " + s.runs + " for " + s.wickets,
      batting.isEmpty()
        ? "No batting data"
        : batting.get(0).get("name") + " scored " + batting.get(0).get("runs"),
      bowling.isEmpty()
        ? "No bowling data"
        : bowling.get(0).get("name") +
            " took " +
            bowling.get(0).get("wickets") +
            " wickets"
    );
    var payload = Map.of(
      "innings",
      s.innings,
      "matchCycle",
      s.cycle,
      "summary",
      highlights.get(0),
      "highlights",
      highlights,
      "source",
      "verified"
    );
    db.update(
      "insert into innings_summaries values('demo',?,?,?) on conflict do nothing",
      s.cycle,
      s.innings,
      encode(payload)
    );
    event("innings_summary", payload);
  }

  public void event(String type, Object data) {
    Map<String, Object> body = json.convertValue(
      data,
      new com.fasterxml.jackson.core.type.TypeReference<
        Map<String, Object>
      >() {}
    );
    body.put("type", type);
    body.put("matchId", "demo");
    db.execute("select pg_advisory_xact_lock(784429)");
    db.update("insert into match_events(payload) values(?)", encode(body));
    if (
      org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations()
        .stream()
        .noneMatch(PubSubSignal.class::isInstance)
    ) {
      org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
        new PubSubSignal()
      );
    }
  }

  private class PubSubSignal
    implements
      org.springframework.transaction.support.TransactionSynchronization
  {

    @Override
    public void afterCommit() {
      try {
        redis.convertAndSend("krikbuzz:events", "demo");
      } catch (org.springframework.dao.DataAccessException ignored) {
        /* Timed durable event reader recovers missed signals. */
      }
    }
  }

  @Transactional(readOnly = true)
  public Map<String, Object> snapshot() {
    State s = state();
    var result = new LinkedHashMap<String, Object>();
    result.put("id", "demo");
    result.put("matchId", "demo");
    result.put("home", "India");
    result.put("away", "Australia");
    result.put("teams", List.of("India", "Australia"));
    result.put("format", "T20");
    result.put("status", s.complete ? "completed" : "live");
    result.put("result", s.result);
    result.put("matchCycle", s.cycle);
    result.put("innings", s.innings);
    result.put("battingTeam", s.battingTeam());
    result.put("score", s.runs + "/" + s.wickets);
    result.put("totalRuns", s.runs);
    result.put("totalWickets", s.wickets);
    result.put("overs", CricketEngine.overs(s.legal));
    result.put("runRate", CricketEngine.rate(s.runs, s.legal));
    result.put("seq", s.seq);
    result.put("lastSeq", s.seq);
    result.put("batsman", s.batting().get(s.striker));
    result.put("nonStriker", s.batting().get(s.partner));
    result.put("bowler", s.bowler());
    result.put("recent", s.recent);
    result.put("partnership", s.partnership);
    result.put("overRuns", s.overRuns);
    result.put("previousOverRuns", s.previousOverRuns);
    result.put("target", s.target);
    result.put("runsRequired", Math.max(0, s.target - s.runs));
    result.put(
      "requiredRunRate",
      s.innings == 2
        ? CricketEngine.rate(Math.max(0, s.target - s.runs), 120 - s.legal)
        : 0
    );
    result.put(
      "predictionOver",
      s.complete || s.eligibleOver() > 20 ? 0 : s.eligibleOver()
    );
    result.put("predictionAvailable", !s.complete && s.eligibleOver() <= 20);
    return result;
  }

  public List<Map> replayBatch(long since, long highWater) {
    return db.query(
      "select payload from balls where match_id='demo' and seq>? and seq<=? order by seq limit 500",
      (rs, i) -> decode(rs.getString(1), Map.class),
      since,
      highWater
    );
  }

  public List<Map> balls(long since) {
    return db.query(
      "select payload from balls where match_id='demo' and seq>? order by seq",
      (rs, i) -> decode(rs.getString(1), Map.class),
      since
    );
  }

  public List<Map> recent() {
    return db.query(
      "select payload from (select seq,payload from balls where match_id='demo' order by seq desc limit 60) b order by seq",
      (rs, i) -> decode(rs.getString(1), Map.class)
    );
  }

  @Transactional
  public Object predict(long user, int innings, int over, String bucket) {
    State s = read(true);
    if (
      !List.of("0-5", "6-10", "11+").contains(bucket)
    ) throw new ResponseStatusException(
      HttpStatus.BAD_REQUEST,
      "Invalid bucket"
    );
    if (
      s.complete ||
      innings != s.innings ||
      over != s.eligibleOver() ||
      over > 20
    ) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Prediction window closed"
    );
    db.update(
      "insert into predictions(user_id,match_id,match_cycle,innings,over_number,bucket) values(?,'demo',?,?,?,?)",
      user,
      s.cycle,
      innings,
      over,
      bucket
    );
    return Map.of(
      "innings",
      innings,
      "over",
      over,
      "bucket",
      bucket,
      "status",
      "accepted"
    );
  }

  public List<Map<String, Object>> leaderboard(long cycle) {
    return db.queryForList(
      "select row_number() over(order by coalesce(sum(p.points),0) desc,count(*) filter(where p.points=10) desc,u.id) rank,u.id as \"userId\",u.name,coalesce(sum(p.points),0) points,count(*) as \"predictionCount\",count(*) filter(where p.points=10) as \"correctPredictionCount\",round(100.0*count(*) filter(where p.points=10)/greatest(count(*) filter(where p.points is not null),1),1) accuracy from predictions p join users u on p.user_id=u.id where match_id='demo' and match_cycle=? group by u.id order by rank",
      cycle
    );
  }

  public Object myPredictions(long user) {
    return db.queryForList(
      "select innings,over_number as \"over\",bucket,points,actual,voided from predictions where match_id='demo' and match_cycle=? and user_id=? order by innings,over_number",
      state().cycle,
      user
    );
  }

  public Object scorecard() {
    long cycle = state().cycle;
    return Map.of(
      "innings",
      db.queryForList(
        "select * from innings where match_id='demo' and cycle=? order by number",
        cycle
      ),
      "batting",
      db.queryForList(
        "with deliveries as (select * from balls where match_id='demo' and cycle=?), participants as (select innings,striker name from deliveries union select innings,partner name from deliveries) select p.innings,p.name,coalesce(sum(d.batter_runs),0) runs,count(d.seq) filter(where d.legal or d.payload::jsonb->>'extraType'='NO_BALL') balls,count(d.seq) filter(where d.batter_runs=4) fours,count(d.seq) filter(where d.batter_runs=6) sixes,coalesce(bool_or(d.wicket),false) dismissed,max(d.bowler) filter(where d.wicket) dismissal from participants p join players roster on roster.name=p.name left join deliveries d on d.innings=p.innings and d.striker=p.name group by p.innings,p.name,roster.position order by p.innings,roster.position",
        cycle
      ),
      "bowling",
      db.queryForList(
        "with overs as (select innings,bowler,over_number,count(*) filter(where legal) legal,sum(batter_runs+extras) runs,count(*) filter(where wicket) wickets,min(seq) seq from balls where match_id='demo' and cycle=? group by innings,bowler,over_number) select innings,bowler name,sum(legal) legal,sum(runs) runs,sum(wickets) wickets,count(*) filter(where legal=6 and runs=0) maidens from overs group by innings,bowler order by innings,min(seq)",
        cycle
      ),
      "extras",
      db.queryForList(
        "select innings,sum(extras) extras from balls where match_id='demo' and cycle=? group by innings",
        cycle
      ),
      "fallOfWickets",
      db.queryForList(
        "select innings,striker name,over_number,ball_number,(payload::jsonb->>'totalRuns')::int runs,(payload::jsonb->>'totalWickets')::int wickets from balls where match_id='demo' and cycle=? and wicket order by seq",
        cycle
      ),
      "overs",
      db.queryForList(
        "select innings,over_number as \"over\",sum(batter_runs+extras) runs,count(*) filter(where wicket) wickets,count(*) filter(where legal) legal from balls where match_id='demo' and cycle=? group by innings,over_number order by innings,over_number",
        cycle
      )
    );
  }

  public Object summaries() {
    return db.query(
      "select payload from innings_summaries where match_id='demo' and cycle=? order by innings",
      (rs, i) -> decode(rs.getString(1), Map.class),
      state().cycle
    );
  }
}
