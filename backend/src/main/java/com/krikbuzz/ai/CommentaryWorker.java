package com.krikbuzz.ai;

import com.krikbuzz.service.MatchService;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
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
  private final boolean reuse;
  private final Map<String, CommentaryPattern> patterns =
    new ConcurrentHashMap<>();

  public CommentaryWorker(
    JdbcTemplate db,
    MatchService matches,
    AiProvider ai,
    TransactionTemplate tx,
    @Value("${AI_COMMENTARY_REUSE:true}") boolean reuse
  ) {
    this.db = db;
    this.matches = matches;
    this.ai = ai;
    this.tx = tx;
    this.reuse = reuse;
  }

  @org.springframework.scheduling.annotation.Async("aiExecutor")
  @Scheduled(fixedDelay = 500)
  public void process() {
    if (reuse) {
      loadPatterns();
      applyPatterns();
      if (patterns.size() == 9) return;
    }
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
    var variants = CommentaryPattern.variants(ball);
    String fallback = variants.get(0);
    var cached = reuse ? patterns.get(CommentaryPattern.outcome(ball)) : null;
    if (cached != null) {
      tx.executeWithoutResult(status -> savePattern(ball, cached, true));
      return;
    }
    var result = ai.askBackground(
      "Select one verified commentary line exactly as written. Reply with the line, no other text.",
      matches.encode(variants)
    );
    boolean verified = result.isPresent() && variants.contains(result.get());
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

  private void loadPatterns() {
    if (patterns.size() == 9) return;
    db.queryForList(
      "select payload from balls where commentary_status='verified' order by seq desc"
    ).forEach(row -> {
      Map ball = matches.decode((String) row.get("payload"), Map.class);
      CommentaryPattern.fromVerified(ball).ifPresent(pattern ->
        patterns.putIfAbsent(CommentaryPattern.outcome(ball), pattern)
      );
    });
  }

  private void applyPatterns() {
    if (patterns.isEmpty()) return;
    var outcomes = List.copyOf(patterns.keySet());
    String placeholders = String.join(
      ",",
      Collections.nCopies(outcomes.size(), "?")
    );
    tx.executeWithoutResult(status -> {
      var rows = db.queryForList(
        "select payload,created_at>=now()-interval '60 seconds' as recent from balls where commentary_status in ('pending','retry','fallback') and (case when wicket then 'W' when extras>0 then payload::jsonb->>'extraType' else batter_runs::text end) in (" +
          placeholders +
          ") order by seq desc limit 64 for update skip locked",
        outcomes.toArray()
      );
      for (var row : rows) {
        Map ball = matches.decode((String) row.get("payload"), Map.class);
        savePattern(
          ball,
          patterns.get(CommentaryPattern.outcome(ball)),
          Boolean.TRUE.equals(row.get("recent"))
        );
      }
    });
  }

  private void savePattern(
    Map ball,
    CommentaryPattern pattern,
    boolean publish
  ) {
    String commentary = pattern.render(ball);
    ball.put("commentary", commentary);
    ball.put("commentarySource", "ai-template");
    ball.put("commentaryTemplateSeq", pattern.evidenceSequence());
    db.update(
      "update balls set commentary=?,payload=?,commentary_status='ai_template' where match_id='demo' and seq=?",
      commentary,
      matches.encode(ball),
      ball.get("seq")
    );
    if (publish) matches.event(
      "commentary",
      Map.of(
        "seq",
        ball.get("seq"),
        "commentary",
        commentary,
        "source",
        "ai-template",
        "templateSeq",
        pattern.evidenceSequence()
      )
    );
  }

  @Scheduled(fixedDelay = 60000)
  public void expireOldJobs() {
    db.update(
      "update balls set commentary_status='fallback' where created_at<now()-interval '2 minutes' and commentary_status in ('pending','retry','processing')"
    );
  }
}
