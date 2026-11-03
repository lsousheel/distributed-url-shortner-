package dev.linklens;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.*;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.springframework.dao.DataIntegrityViolationException;

class UrlServiceTest {
  static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

  static Settings settings() {
    return new Settings(
        "http://localhost:8080",
        true,
        Duration.ofMinutes(10),
        2,
        2,
        Duration.ofSeconds(1),
        "a-test-only-shared-secret-of-32-characters",
        "");
  }

  final MappingRepository repository = mock(MappingRepository.class);
  final MappingWriter writer = mock(MappingWriter.class);
  final MappingCache cache = mock(MappingCache.class);
  final CodeGenerator codes = mock(CodeGenerator.class);
  final UrlService service =
      new UrlService(
          repository, writer, cache, codes, Clock.fixed(NOW, ZoneOffset.UTC), settings());
  final Mapping mapping = new Mapping("abcd1234", "https://example.com", NOW, null);

  @BeforeEach
  void setup() {
    when(cache.get(anyString())).thenReturn(Optional.empty());
  }

  @Test
  void hitAvoidsDatabase() {
    when(cache.get(mapping.code)).thenReturn(Optional.of(mapping));
    assertSame(mapping, service.resolve(mapping.code));
    verifyNoInteractions(repository);
  }

  @Test
  void missReadsAndCachesDatabase() {
    when(repository.findByCode(mapping.code)).thenReturn(Optional.of(mapping));
    assertSame(mapping, service.resolve(mapping.code));
    verify(cache).put(mapping);
  }

  @Test
  void expiredCacheHitReturnsGoneWithoutDatabase() {
    mapping.expiresAt = NOW;
    when(cache.get(mapping.code)).thenReturn(Optional.of(mapping));
    assertEquals(410, assertThrows(ApiException.class, () -> service.resolve(mapping.code)).status);
    verifyNoInteractions(repository);
  }

  @Test
  void unknownReturns404() {
    when(repository.findByCode(mapping.code)).thenReturn(Optional.empty());
    assertEquals(404, assertThrows(ApiException.class, () -> service.resolve(mapping.code)).status);
  }

  @Test
  void expiredDatabaseMappingIsNotCached() {
    mapping.expiresAt = NOW.minusSeconds(1);
    when(repository.findByCode(mapping.code)).thenReturn(Optional.of(mapping));
    assertEquals(410, assertThrows(ApiException.class, () -> service.resolve(mapping.code)).status);
    verify(cache, never()).put(any());
  }

  @Test
  void collisionsRetryAndReturnPersistedMapping() {
    when(codes.next()).thenReturn("collision", "abcd1234");
    when(writer.insert(any()))
        .thenThrow(
            new DataIntegrityViolationException(
                "collision", new java.sql.SQLException("unique", "23505")))
        .thenReturn(mapping);
    assertSame(mapping, service.create(new UrlInput(mapping.destinationUrl, null)));
    verify(writer, times(2)).insert(any());
  }

  @Test
  void collisionsHaveBoundedRetries() {
    when(codes.next()).thenReturn("abcd1234");
    when(writer.insert(any()))
        .thenThrow(
            new DataIntegrityViolationException(
                "collision", new java.sql.SQLException("unique", "23505")));
    assertEquals(
        503,
        assertThrows(
                ApiException.class,
                () -> service.create(new UrlInput(mapping.destinationUrl, null)))
            .status);
    verify(writer, times(5)).insert(any());
  }

  @Test
  void otherIntegrityErrorsDoNotRetry() {
    when(codes.next()).thenReturn("abcd1234");
    when(writer.insert(any())).thenThrow(new DataIntegrityViolationException("not collision"));
    assertThrows(
        DataIntegrityViolationException.class,
        () -> service.create(new UrlInput(mapping.destinationUrl, null)));
    verify(writer).insert(any());
  }

  @Test
  void saturatedFallbackRejectsExcessWork() throws Exception {
    var entered = new java.util.concurrent.CountDownLatch(2);
    var release = new java.util.concurrent.CountDownLatch(1);
    when(repository.findByCode(mapping.code))
        .thenAnswer(
            invocation -> {
              entered.countDown();
              release.await();
              return Optional.of(mapping);
            });
    try (var executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
      var first = executor.submit(() -> service.resolve(mapping.code));
      var second = executor.submit(() -> service.resolve(mapping.code));
      try {
        assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS));
        assertEquals(
            503, assertThrows(ApiException.class, () -> service.resolve(mapping.code)).status);
      } finally {
        release.countDown();
      }
      assertSame(mapping, first.get());
      assertSame(mapping, second.get());
    }
  }
}
