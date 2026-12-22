package com.krikbuzz.ai;

import com.krikbuzz.service.MatchService;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class SummaryWorker {

  private final JdbcTemplate db;
  private final MatchService matches;
  private final AiProvider ai;
  private final TransactionTemplate tx;
  private final boolean reuse;

  public SummaryWorker(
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
  @Scheduled(fixedDelay = 2000)
  public void process() {
    if (reuse && applyVerifiedPattern()) return;
    if (!ai.configured()) return;
    var row = tx.execute(status -> {
      var rows = db.queryForList(
        "select cycle,innings,payload from innings_summaries where ai_status='pending' or (ai_status='processing' and ai_claimed_at<now()-interval '2 minutes') order by cycle,innings limit 1 for update skip locked"
      );
      if (rows.isEmpty()) return null;
      var item = rows.get(0);
      db.update(
        "update innings_summaries set ai_status='processing',ai_claimed_at=now() where match_id='demo' and cycle=? and innings=?",
        item.get("cycle"),
        item.get("innings")
      );
      return item;
    });
    if (row == null) return;
    Map data = matches.decode((String) row.get("payload"), Map.class);
    List<?> highlights = (List<?>) data.get("highlights");
    String original = (String) data.get("summary");
    String alternative =
      "Innings review: " +
      String.join(". ", highlights.stream().map(Object::toString).toList()) +
      ".";
    var result = ai.askBackground(
      "Select exactly one factual innings summary from the supplied list. Return only the exact selected sentence. Do not add details.",
      matches.encode(List.of(original, alternative))
    );
    boolean verified =
      result.isPresent() &&
      List.of(original, alternative).contains(result.get());
    if (verified) {
      data.put("summary", result.get());
      data.put("source", "ai");
    }
    tx.executeWithoutResult(status -> {
      db.update(
        "update innings_summaries set payload=?,ai_status=? where match_id='demo' and cycle=? and innings=?",
        matches.encode(data),
        verified ? "verified" : "fallback",
        row.get("cycle"),
        row.get("innings")
      );
      matches.event("innings_summary", data);
    });
  }

  private boolean applyVerifiedPattern() {
    var verified = db.queryForList(
      "select cycle,innings,payload from innings_summaries where ai_status='verified' order by cycle desc,innings desc limit 1"
    );
    if (verified.isEmpty()) return false;
    var evidence = verified.get(0);
    Map source = matches.decode((String) evidence.get("payload"), Map.class);
    List<?> sourceHighlights = (List<?>) source.get("highlights");
    boolean fullReview = source.get("summary").equals(review(sourceHighlights));
    if (
      !fullReview && !source.get("summary").equals(sourceHighlights.get(0))
    ) return false;
    tx.executeWithoutResult(status -> {
      var rows = db.queryForList(
        "select cycle,innings,payload from innings_summaries where ai_status in ('pending','fallback') or (ai_status='processing' and ai_claimed_at<now()-interval '2 minutes') order by cycle desc,innings desc limit 16 for update skip locked"
      );
      for (var row : rows) {
        Map data = matches.decode((String) row.get("payload"), Map.class);
        List<?> highlights = (List<?>) data.get("highlights");
        data.put(
          "summary",
          fullReview ? review(highlights) : highlights.get(0)
        );
        data.put("source", "ai-template");
        data.put("summaryTemplateCycle", evidence.get("cycle"));
        data.put("summaryTemplateInnings", evidence.get("innings"));
        db.update(
          "update innings_summaries set payload=?,ai_status='ai_template' where match_id='demo' and cycle=? and innings=?",
          matches.encode(data),
          row.get("cycle"),
          row.get("innings")
        );
        matches.event("innings_summary", data);
      }
    });
    return true;
  }

  private static String review(List<?> highlights) {
    return (
      "Innings review: " +
      String.join(". ", highlights.stream().map(Object::toString).toList()) +
      "."
    );
  }
}
