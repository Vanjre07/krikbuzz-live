package com.krikbuzz.ai;

import com.krikbuzz.service.MatchService;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class CommentaryWorker {

  private final JdbcTemplate db;
  private final MatchService matches;
  private final AiProvider ai;
  private final TransactionTemplate tx;

  public CommentaryWorker(
    JdbcTemplate db,
    MatchService matches,
    AiProvider ai,
    TransactionTemplate tx
  ) {
    this.db = db;
    this.matches = matches;
    this.ai = ai;
    this.tx = tx;
  }

  @org.springframework.scheduling.annotation.Async("aiExecutor")
  @Scheduled(fixedDelay = 500)
  public void process() {
    if (!ai.configured()) return;
    var row = tx.execute(status -> {
      var rows = db.queryForList(
        "select seq,payload,commentary_attempts from balls where created_at>=now()-interval '60 seconds' and (commentary_status='pending' or (commentary_status='retry' and commentary_claimed_at<now()-interval '15 seconds')) order by seq desc limit 1 for update skip locked"
      );
      if (rows.isEmpty()) return null;
      var item = rows.get(0);
      db.update(
        "update balls set commentary_status='processing',commentary_claimed_at=now(),commentary_attempts=commentary_attempts+1 where match_id='demo' and seq=?",
        item.get("seq")
      );
      return item;
    });
    if (row == null) return;
    Map ball = matches.decode((String) row.get("payload"), Map.class);
    String batter = (String) ball.get("batsman"),
      bowler = (String) ball.get("bowler");
    String fallback = (String) ball.get("commentary");
    String alternative = Boolean.TRUE.equals(ball.get("isWicket"))
      ? "Wicket! " + bowler + " dismisses " + batter + "."
      : ((Number) ball.get("extras")).intValue() > 0
        ? bowler + " delivers an extra to " + batter + "."
        : batter + " scores " + ball.get("batterRuns") + " off " + bowler + ".";
    var result = ai.askBackground(
      "Select one verified commentary line exactly as written. Reply with the line, no other text.",
      matches.encode(List.of(fallback, alternative))
    );
    boolean verified =
      result.isPresent() &&
      List.of(fallback, alternative).contains(result.get());
    String commentary = verified ? result.get() : fallback;
    String jobStatus = verified
      ? "verified"
      : ((Number) row.get("commentary_attempts")).intValue() < 1
        ? "retry"
        : "fallback";
    tx.executeWithoutResult(status -> {
      ball.put("commentary", commentary);
      ball.put("commentarySource", verified ? "ai" : "fallback");
      db.update(
        "update balls set commentary=?,payload=?,commentary_status=? where match_id='demo' and seq=?",
        commentary,
        matches.encode(ball),
        jobStatus,
        row.get("seq")
      );
      matches.event(
        "commentary",
        Map.of(
          "seq",
          row.get("seq"),
          "commentary",
          commentary,
          "source",
          verified ? "ai" : "fallback"
        )
      );
    });
  }

  @Scheduled(fixedDelay = 60000)
  public void expireOldJobs() {
    db.update("update balls set commentary_status='fallback' where created_at<now()-interval '2 minutes' and commentary_status in ('pending','retry','processing')");
  }
}
