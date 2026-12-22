package com.krikbuzz.ai;

import com.krikbuzz.service.MatchService;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Individualized provider decisions can upgrade cached wording without a request per ball. */
@Component
class CommentaryBatchWorker {

  private final JdbcTemplate db;
  private final MatchService matches;
  private final AiProvider ai;
  private final TransactionTemplate tx;
  private final int batchSize;
  private final boolean reuse;

  CommentaryBatchWorker(
    JdbcTemplate db,
    MatchService matches,
    AiProvider ai,
    TransactionTemplate tx,
    @Value("${AI_COMMENTARY_REUSE:true}") boolean reuse,
    @Value("${AI_COMMENTARY_BATCH_SIZE:512}") int batchSize
  ) {
    this.db = db;
    this.matches = matches;
    this.ai = ai;
    this.tx = tx;
    this.reuse = reuse;
    this.batchSize = Math.max(0, Math.min(1024, batchSize));
  }

  @Async("aiExecutor")
  @Scheduled(fixedDelay = 60000)
  public void verifyBatch() {
    if (!reuse || batchSize == 0 || !ai.configured()) return;
    var rows = tx.execute(status -> {
      var candidates = db.queryForList(
        "select seq,payload from balls where commentary_status='ai_template' and (commentary_claimed_at is null or commentary_claimed_at<now()-interval '15 minutes') order by seq limit ? for update skip locked",
        batchSize
      );
      if (candidates.size() < batchSize) return List.<Map<String, Object>>of();
      db.batchUpdate(
        "update balls set commentary_claimed_at=now() where match_id='demo' and seq=?",
        candidates
          .stream()
          .map(row -> new Object[] { row.get("seq") })
          .toList()
      );
      return candidates;
    });
    if (rows == null || rows.isEmpty()) return;
    var balls = rows
      .stream()
      .map(row -> matches.decode((String) row.get("payload"), Map.class))
      .toList();
    var variants = balls.stream().map(CommentaryPattern::variants).toList();
    var result = ai.askBackground(
      "For every delivery, choose its most natural verified commentary. Each array item contains two factual alternatives. Return only a JSON array of integers, exactly one 0 or 1 for each item in the original order. Do not add text or invent details.",
      matches.encode(variants),
      Duration.ofSeconds(30)
    );
    if (result.isEmpty()) return;
    List<?> choices;
    try {
      choices = matches.decode(result.get(), List.class);
    } catch (RuntimeException invalid) {
      return;
    }
    if (!validChoices(choices, balls.size())) return;
    tx.executeWithoutResult(status -> {
      for (int i = 0; i < balls.size(); i++) {
        Map ball = balls.get(i);
        String commentary = variants
          .get(i)
          .get(((Number) choices.get(i)).intValue());
        ball.put("commentary", commentary);
        ball.put("commentarySource", "ai");
        ball.remove("commentaryTemplateSeq");
        db.update(
          "update balls set commentary=?,payload=?,commentary_status='verified' where match_id='demo' and seq=? and commentary_status='ai_template'",
          commentary,
          matches.encode(ball),
          ball.get("seq")
        );
      }
    });
  }

  static boolean validChoices(List<?> choices, int count) {
    return (
      choices != null &&
      choices.size() == count &&
      choices
        .stream()
        .allMatch(
          choice ->
            choice instanceof Integer number && (number == 0 || number == 1)
        )
    );
  }
}
