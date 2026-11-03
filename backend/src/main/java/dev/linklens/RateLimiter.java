package dev.linklens;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
public class RateLimiter {
  // One anchored fixed window per client. Denied requests do not extend the window.
  private static final DefaultRedisScript<Long> SCRIPT =
      new DefaultRedisScript<>(
          """
          local n = redis.call('INCR', KEYS[1])
          if n == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end
          local ttl = redis.call('PTTL', KEYS[1])
          if ttl < 0 then redis.call('PEXPIRE', KEYS[1], ARGV[1]); ttl = tonumber(ARGV[1]) end
          if n > tonumber(ARGV[2]) then return math.max(1, ttl) end
          return 0
          """,
          Long.class);
  private final StringRedisTemplate redis;
  private final Settings settings;

  public RateLimiter(StringRedisTemplate redis, Settings settings) {
    this.redis = redis;
    this.settings = settings;
  }

  public void check(String client) {
    Long wait;
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(
          new SecretKeySpec(
              settings.rateKeySecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      String key =
          "linklens:rate:"
              + HexFormat.of().formatHex(mac.doFinal(client.getBytes(StandardCharsets.UTF_8)));
      wait =
          redis.execute(
              SCRIPT,
              List.of(key),
              Long.toString(settings.rateWindow().toMillis()),
              Integer.toString(settings.rateLimit()));
      if (wait == null) throw new IllegalStateException();
    } catch (Exception e) {
      throw new ApiException(503, "Link creation is temporarily unavailable. Please try again.", 2);
    }
    if (wait > 0)
      throw new ApiException(
          429, "Too many links created. Please wait before trying again.", (wait + 999) / 1000);
  }
}
