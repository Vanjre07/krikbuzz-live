package com.krikbuzz.websocket;

import com.krikbuzz.service.MatchService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class MatchSocket extends TextWebSocketHandler {

  private final JdbcTemplate db;
  private final MatchService matches;
  private final Map<String, Client> clients = new ConcurrentHashMap<>();
  private final ExecutorService workers = Executors.newFixedThreadPool(64);
  private long cursor;

  public MatchSocket(JdbcTemplate db, MatchService matches) {
    this.db = db;
    this.matches = matches;
  }

  @PostConstruct
  void initialize() {
    cursor = db.queryForObject(
      "select coalesce(max(id),0) from match_events",
      Long.class
    );
  }

  private class Client {

    final WebSocketSession session;
    final ArrayBlockingQueue<Runnable> queue = new ArrayBlockingQueue<>(256);
    final java.util.concurrent.atomic.AtomicBoolean running =
      new java.util.concurrent.atomic.AtomicBoolean();
    long seq;
    volatile long lastPong = System.nanoTime();

    Client(WebSocketSession session, long seq) {
      this.session = new ConcurrentWebSocketSessionDecorator(
        session,
        5000,
        512 * 1024
      );
      this.seq = seq;
    }

    void enqueue(Runnable task) {
      if (!session.isOpen()) return;
      if (!queue.offer(task)) {
        close();
        return;
      }
      schedule();
    }

    void schedule() {
      if (running.compareAndSet(false, true)) workers.execute(() -> {
        try {
          Runnable task;
          while (session.isOpen() && (task = queue.poll()) != null) task.run();
        } catch (Exception ex) {
          close();
        } finally {
          running.set(false);
          if (!queue.isEmpty() && session.isOpen()) schedule();
        }
      });
    }

    void send(Object payload) {
      try {
        session.sendMessage(new TextMessage(matches.encode(payload)));
      } catch (IOException ex) {
        close();
      }
    }

    void delivery(Map payload) {
      long next = ((Number) payload.get("seq")).longValue();
      if (next <= seq) return;
      if (next > seq + 1) {
        replay();
        if (next <= seq) return;
      }
      if (next != seq + 1) {
        close();
        return;
      }
      send(payload);
      if (session.isOpen()) seq = next;
    }

    void replay() {
      long highWater = matches.state().seq;
      while (seq < highWater && session.isOpen()) {
        var batch = matches.replayBatch(seq, highWater);
        if (batch.isEmpty()) {
          close();
          return;
        }
        for (var ball : batch) {
          if (!session.isOpen()) return;
          long next = ((Number) ball.get("seq")).longValue();
          if (next != seq + 1) {
            close();
            return;
          }
          send(ball);
          if (session.isOpen()) seq = next;
        }
      }
    }

    void event(Map body) {
      if ("ball".equals(body.get("type"))) delivery(body);
      else send(body);
    }

    void close() {
      clients.remove(session.getId());
      queue.clear();
      try {
        session.close(CloseStatus.SESSION_NOT_RELIABLE);
      } catch (IOException ignored) {}
    }
  }

  @Override
  public synchronized void afterConnectionEstablished(
    WebSocketSession session
  ) throws Exception {
    var parameters = UriComponentsBuilder.fromUri(session.getUri())
      .build()
      .getQueryParams();
    if (!"demo".equals(parameters.getFirst("matchId"))) {
      session.close(CloseStatus.BAD_DATA);
      return;
    }
    long since;
    try {
      since = Math.max(
        0,
        Long.parseLong(
          Optional.ofNullable(parameters.getFirst("since")).orElse("0")
        )
      );
    } catch (NumberFormatException ex) {
      session.close(CloseStatus.BAD_DATA);
      return;
    }
    if (since > matches.state().seq) {
      session.close(CloseStatus.BAD_DATA);
      return;
    }
    Client client = new Client(session, since);
    clients.put(session.getId(), client);
    client.enqueue(client::replay);
  }

  @Scheduled(fixedDelay = 180)
  public synchronized void dispatch() {
    if (clients.isEmpty()) {
      cursor = db.queryForObject(
        "select coalesce(max(id),0) from match_events",
        Long.class
      );
      return;
    }
    var rows = db.queryForList(
      "select id,payload from match_events where id>? order by id limit 1000",
      cursor
    );
    for (var row : rows) {
      Map event = matches.decode((String) row.get("payload"), Map.class);
      for (Client c : clients.values()) c.enqueue(() -> c.event(event));
      cursor = ((Number) row.get("id")).longValue();
    }
  }

  @Scheduled(fixedDelay = 20000)
  void heartbeat() {
    for (Client c : clients.values()) {
      if (System.nanoTime() - c.lastPong > TimeUnit.SECONDS.toNanos(65)) {
        c.close();
        continue;
      }
      c.enqueue(() -> {
        try {
          c.session.sendMessage(new PingMessage());
        } catch (IOException e) {
          c.close();
        }
      });
    }
  }

  @Override
  protected void handlePongMessage(
    WebSocketSession session,
    PongMessage message
  ) {
    Client client = clients.get(session.getId());
    if (client != null) client.lastPong = System.nanoTime();
  }

  @Override
  public void afterConnectionClosed(WebSocketSession s, CloseStatus status) {
    clients.remove(s.getId());
  }

  @Override
  public void handleTransportError(WebSocketSession s, Throwable error) {
    Client c = clients.get(s.getId());
    if (c != null) c.close();
  }

  @PreDestroy
  void stop() {
    clients.values().forEach(Client::close);
    workers.shutdownNow();
  }
}
