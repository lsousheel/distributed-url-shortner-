package dev.linklens;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.Base64;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class MappingCache {
  private final StringRedisTemplate redis;
  private final Settings settings;
  private final Clock clock;
  private final AtomicLong retryAt = new AtomicLong();

  public MappingCache(StringRedisTemplate redis, Settings settings, Clock clock) {
    this.redis = redis;
    this.settings = settings;
    this.clock = clock;
  }

  public Optional<Mapping> get(String code) {
    if (!settings.cacheEnabled() || clock.millis() < retryAt.get()) return Optional.empty();
    try {
      String value = redis.opsForValue().get("linklens:cache:" + code);
      if (value == null) return Optional.empty();
      String[] fields = value.split("\\|", -1);
      return Optional.of(
          new Mapping(
              code,
              new String(Base64.getDecoder().decode(fields[0]), StandardCharsets.UTF_8),
              Instant.parse(fields[1]),
              fields[2].isEmpty() ? null : Instant.parse(fields[2])));
    } catch (RuntimeException e) {
      retryAt.set(clock.millis() + 2000);
      return Optional.empty();
    }
  }

  public void put(Mapping mapping) {
    if (!settings.cacheEnabled() || clock.millis() < retryAt.get()) return;
    long ttl = settings.cacheTtl().toMillis();
    if (mapping.expiresAt != null)
      ttl = Math.min(ttl, Duration.between(clock.instant(), mapping.expiresAt).toMillis());
    if (ttl < 1) return; // Never round up or accidentally write a persistent key.
    try {
      String value =
          Base64.getEncoder()
                  .encodeToString(mapping.destinationUrl.getBytes(StandardCharsets.UTF_8))
              + "|"
              + mapping.createdAt
              + "|"
              + (mapping.expiresAt == null ? "" : mapping.expiresAt);
      redis.opsForValue().set("linklens:cache:" + mapping.code, value, Duration.ofMillis(ttl));
    } catch (RuntimeException e) {
      retryAt.set(clock.millis() + 2000);
    }
  }
}
