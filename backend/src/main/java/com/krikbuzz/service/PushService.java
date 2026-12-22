package com.krikbuzz.service;

import java.net.URI;
import java.security.Security;
import java.util.*;
import java.util.concurrent.TimeUnit;
import nl.martijndwars.webpush.Encoding;
import nl.martijndwars.webpush.Notification;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PushService {

  private final JdbcTemplate db;
  private final TransactionTemplate tx;
  private final MatchService matches;
  private final String publicKey;
  private final nl.martijndwars.webpush.PushService provider;

  public PushService(
    JdbcTemplate db,
    TransactionTemplate tx,
    MatchService matches,
    @Value("${VAPID_PUBLIC_KEY:}") String publicKey,
    @Value("${VAPID_PRIVATE_KEY:}") String privateKey,
    @Value("${VAPID_SUBJECT:}") String subject
  ) throws Exception {
    this.db = db;
    this.tx = tx;
    this.matches = matches;
    this.publicKey = publicKey;
    if (publicKey.isBlank() || privateKey.isBlank() || subject.isBlank()) {
      provider = null;
      return;
    }
    if (Security.getProvider("BC") == null) Security.addProvider(
      new BouncyCastleProvider()
    );
    provider = new nl.martijndwars.webpush.PushService(
      publicKey,
      privateKey,
      subject
    );
  }

  public Map<String, String> key() {
    return Map.of("publicKey", provider == null ? "" : publicKey);
  }

  public void subscribe(
    long user,
    String endpoint,
    String p256dh,
    String auth
  ) {
    if (provider == null) throw new ResponseStatusException(
      HttpStatus.SERVICE_UNAVAILABLE,
      "Push is not configured"
    );
    URI uri = URI.create(endpoint);
    String host = uri.getHost();
    if (
      !"https".equalsIgnoreCase(uri.getScheme()) ||
      host == null ||
      uri.getUserInfo() != null ||
      uri.getPort() != -1 ||
      !(
        host.equals("fcm.googleapis.com") ||
        host.endsWith(".push.services.mozilla.com") ||
        host.equals("updates.push.services.mozilla.com") ||
        host.endsWith(".push.apple.com") ||
        host.endsWith(".notify.windows.com")
      )
    ) throw new ResponseStatusException(
      HttpStatus.BAD_REQUEST,
      "Unsupported push endpoint"
    );
    if (
      Base64.getUrlDecoder().decode(p256dh).length != 65 ||
      Base64.getUrlDecoder().decode(auth).length != 16
    ) throw new ResponseStatusException(
      HttpStatus.BAD_REQUEST,
      "Invalid push keys"
    );
    db.update(
      "insert into push_subscriptions(endpoint,p256dh,auth,user_id) values(?,?,?,?) on conflict(endpoint) do update set p256dh=excluded.p256dh,auth=excluded.auth where push_subscriptions.user_id=excluded.user_id",
      endpoint,
      p256dh,
      auth,
      user
    );
  }

  public void remove(long user, String endpoint) {
    db.update(
      "delete from push_subscriptions where endpoint=? and user_id=?",
      endpoint,
      user
    );
  }

  @Scheduled(fixedDelay = 1000)
  public void notifyWickets() {
    if (provider == null) return;
    var wicket = tx.execute(status -> {
      Long cursor = db.queryForObject(
        "select seq from push_cursor where id=1 for update",
        Long.class
      );
      if (cursor == 0) {
        db.update(
          "update push_cursor set seq=(select coalesce(max(seq),0) from balls) where id=1"
        );
        return null;
      }
      var rows = db.queryForList(
        "select seq,payload from balls where seq>? and wicket order by seq limit 1",
        cursor
      );
      if (rows.isEmpty()) return null;
      var ball = rows.get(0);
      db.update("update push_cursor set seq=? where id=1", ball.get("seq"));
      return ball;
    });
    if (wicket == null) return;
    Map ball = matches.decode((String) wicket.get("payload"), Map.class);
    String payload = matches.encode(
      Map.of(
        "title",
        "Wicket!",
        "body",
        ball.get("commentary"),
        "seq",
        ball.get("seq")
      )
    );
    int accepted = 0,
      failed = 0,
      expired = 0;
    for (var sub : db.queryForList(
      "select endpoint,p256dh,auth from push_subscriptions limit 1000"
    )) {
      String endpoint = (String) sub.get("endpoint");
      try {
        var notification = new Notification(
          endpoint,
          (String) sub.get("p256dh"),
          (String) sub.get("auth"),
          payload
        );
        var response = provider
          .sendAsync(notification, Encoding.AES128GCM)
          .get(4, TimeUnit.SECONDS);
        int code = response.getStatusLine().getStatusCode();
        if (code >= 200 && code < 300) accepted++;
        else if (code == 404 || code == 410) {
          db.update(
            "delete from push_subscriptions where endpoint=?",
            endpoint
          );
          expired++;
        } else failed++;
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return;
      } catch (Exception ignored) {
        failed++;
      }
    }
    if (accepted + failed + expired > 0) org.slf4j.LoggerFactory.getLogger(
      PushService.class
    ).info(
      "Wicket push seq={} accepted={} failed={} expired={}",
      ball.get("seq"),
      accepted,
      failed,
      expired
    );
  }
}
