package com.krikbuzz.ai;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
public class AiBudget {

  private static final String REQUESTS = "krikbuzz:ai:requests";
  private static final String COOLDOWN = "krikbuzz:ai:cooldown";
  private static final DefaultRedisScript<Long> PERMIT = new DefaultRedisScript<>(
    """
    if redis.call('EXISTS', KEYS[2]) == 1 then return 0 end
    local t = redis.call('TIME')
    local now = t[1] * 1000 + math.floor(t[2] / 1000)
    redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', now - 86400000)
    local day = redis.call('ZCARD', KEYS[1])
    local minute = redis.call('ZCOUNT', KEYS[1], now - 60000, '+inf')
    if day >= tonumber(ARGV[1]) or minute >= tonumber(ARGV[2]) then return 0 end
    redis.call('ZADD', KEYS[1], now, ARGV[3])
    redis.call('PEXPIRE', KEYS[1], 86400000)
    return 1
    """,
    Long.class
  );
  private final StringRedisTemplate redis;
  private final int perMinute;
  private final int perDay;

  public AiBudget(
    StringRedisTemplate redis,
    @Value("${AI_REQUESTS_PER_MINUTE:12}") int perMinute,
    @Value("${AI_REQUESTS_PER_DAY:100}") int perDay
  ) {
    this.redis = redis;
    this.perMinute = Math.max(1, perMinute);
    this.perDay = Math.max(1, perDay);
  }

  public boolean acquire(boolean background) {
    // Leave part of the allowance available for fan questions and moderation.
    int dailyLimit = background ? Math.max(1, perDay * 4 / 5) : perDay;
    int minuteLimit = background ? Math.max(1, perMinute * 2 / 3) : perMinute;
    try {
      Long result = redis.execute(
        PERMIT,
        List.of(REQUESTS, COOLDOWN),
        Integer.toString(dailyLimit),
        Integer.toString(minuteLimit),
        UUID.randomUUID().toString()
      );
      return Long.valueOf(1).equals(result);
    } catch (DataAccessException unavailable) {
      return false;
    }
  }

  public void cooldown(Duration duration) {
    try {
      redis.opsForValue().setIfAbsent(COOLDOWN, "1", duration);
    } catch (DataAccessException ignored) {
      // The provider is already disabled while Redis is unavailable.
    }
  }
}
