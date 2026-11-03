package dev.linklens;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.*;
import org.springframework.mock.web.MockHttpServletRequest;

class CacheAndIdentityTest {
  @Test
  void cacheFailureFallsBackAndCooldownSkipsRepeatedRedisCalls() {
    var redis = mock(StringRedisTemplate.class);
    when(redis.opsForValue()).thenThrow(new RuntimeException("unavailable"));
    var cache =
        new MappingCache(
            redis, UrlServiceTest.settings(), Clock.fixed(UrlServiceTest.NOW, ZoneOffset.UTC));
    assertTrue(cache.get("abcd1234").isEmpty());
    assertTrue(cache.get("abcd1234").isEmpty());
    verify(redis).opsForValue();
  }

  @Test
  @SuppressWarnings("unchecked")
  void ttlIsCappedAndSubMillisecondLifetimeIsNotWritten() {
    var redis = mock(StringRedisTemplate.class);
    ValueOperations<String, String> values = mock(ValueOperations.class);
    when(redis.opsForValue()).thenReturn(values);
    var cache =
        new MappingCache(
            redis, UrlServiceTest.settings(), Clock.fixed(UrlServiceTest.NOW, ZoneOffset.UTC));
    cache.put(
        new Mapping(
            "abcd1234",
            "https://example.com",
            UrlServiceTest.NOW,
            UrlServiceTest.NOW.plusMillis(1500)));
    verify(values).set(eq("linklens:cache:abcd1234"), anyString(), eq(Duration.ofMillis(1500)));
    cache.put(
        new Mapping(
            "near1234",
            "https://example.com",
            UrlServiceTest.NOW,
            UrlServiceTest.NOW.plusNanos(999999)));
    verifyNoMoreInteractions(values);
  }

  @Test
  void untrustedForwardingHeaderIsIgnored() {
    var request = new MockHttpServletRequest();
    request.setRemoteAddr("192.0.2.1");
    request.addHeader("X-Forwarded-For", "1.2.3.4");
    assertEquals("192.0.2.1", new ClientIdentity(UrlServiceTest.settings()).address(request));
  }

  @Test
  void trustedChainStopsAtFirstUntrustedAddress() {
    var s = UrlServiceTest.settings();
    var identity =
        new ClientIdentity(
            new Settings(
                s.publicBaseUrl(),
                true,
                s.cacheTtl(),
                2,
                2,
                s.rateWindow(),
                s.rateKeySecret(),
                "127.0.0.1"));
    var request = new MockHttpServletRequest();
    request.setRemoteAddr("127.0.0.1");
    request.addHeader("X-Forwarded-For", "1.2.3.4, 192.0.2.7");
    assertEquals("192.0.2.7", identity.address(request));
  }

  @Test
  void limiterFailsClosed() {
    var redis = mock(StringRedisTemplate.class);
    when(redis.execute(
            any(org.springframework.data.redis.core.script.RedisScript.class),
            anyList(),
            any(Object[].class)))
        .thenThrow(new RuntimeException());
    assertEquals(
        503,
        assertThrows(
                ApiException.class,
                () -> new RateLimiter(redis, UrlServiceTest.settings()).check("127.0.0.1"))
            .status);
  }
}
