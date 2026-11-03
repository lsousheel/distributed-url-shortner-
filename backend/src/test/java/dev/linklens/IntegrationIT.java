package dev.linklens;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class IntegrationIT {
  // Default requires Docker; explicit native mode permits the SAME tests against dedicated local
  // real services.
  static final boolean NATIVE = Boolean.getBoolean("linklens.nativeIntegration");
  static final PostgreSQLContainer POSTGRES =
      NATIVE ? null : new PostgreSQLContainer("postgres:17.11-alpine");
  static final GenericContainer<?> REDIS =
      NATIVE ? null : new GenericContainer<>("redis:8.10.3-alpine").withExposedPorts(6379);

  static {
    if (!NATIVE) {
      POSTGRES.start();
      REDIS.start();
    }
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add(
        "spring.datasource.url",
        () -> NATIVE ? "jdbc:postgresql://localhost:55432/linklens_test" : POSTGRES.getJdbcUrl());
    registry.add("spring.datasource.username", () -> NATIVE ? "linklens" : POSTGRES.getUsername());
    registry.add("spring.datasource.password", () -> NATIVE ? "" : POSTGRES.getPassword());
    registry.add("spring.data.redis.host", () -> NATIVE ? "localhost" : REDIS.getHost());
    registry.add("spring.data.redis.port", () -> NATIVE ? 56379 : REDIS.getMappedPort(6379));
    registry.add("spring.data.redis.database", () -> 1);
    registry.add("linklens.rate-limit", () -> 3);
  }

  @LocalServerPort int port;
  @Autowired MappingRepository repository;
  @Autowired MappingWriter writer;
  @Autowired MappingCache cache;
  @Autowired StringRedisTemplate redis;
  @Autowired ObjectMapper json;
  @Autowired Settings settings;
  final HttpClient client =
      HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

  @BeforeEach
  void cleanDedicatedTestStores() {
    repository.deleteAll();
    Objects.requireNonNull(redis.getConnectionFactory()).getConnection().serverCommands().flushDb();
  }

  HttpResponse<String> request(String method, String path, String body) throws Exception {
    var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    if (method.equals("POST"))
      builder
          .header("Content-Type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofString(body));
    else builder.GET();
    return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
  }

  @Test
  void creationPersistsRedirectsAndCaches() throws Exception {
    var response =
        request("POST", "/api/urls", "{\"destinationUrl\":\"https://example.com/test?q=1\"}");
    assertEquals(201, response.statusCode(), response.body());
    String code = json.readTree(response.body()).get("code").asString();
    assertTrue(repository.findByCode(code).isPresent());
    assertEquals(
        "http://localhost:8080/s/" + code,
        json.readTree(response.body()).get("shortUrl").asString());
    for (int i = 0; i < 2; i++) {
      var redirect = request("GET", "/s/" + code, "");
      assertEquals(302, redirect.statusCode());
      assertEquals(
          "https://example.com/test?q=1", redirect.headers().firstValue("Location").orElseThrow());
      assertEquals("no-store", redirect.headers().firstValue("Cache-Control").orElseThrow());
    }
    assertNotNull(redis.opsForValue().get("linklens:cache:" + code));
    assertEquals(
        400,
        request("POST", "/api/urls", "{\"destinationUrl\":\"ftp://example.com\"}").statusCode());
  }

  @Test
  void unknownExpiredAndNonSpaRoutesReturnErrors() throws Exception {
    writer.insert(
        new Mapping(
            "expired1",
            "https://example.com",
            Instant.now().minusSeconds(10),
            Instant.now().minusSeconds(1)));
    assertEquals(410, request("GET", "/s/expired1", "").statusCode());
    assertEquals(404, request("GET", "/s/unknown1", "").statusCode());
    assertEquals(404, request("GET", "/api/missing", "").statusCode());
    assertEquals(404, request("GET", "/assets/missing.js", "").statusCode());
  }

  @Test
  void expiredMappingInRedisIsRejectedEvenWithLiveRedisTtl() throws Exception {
    String value =
        Base64.getEncoder().encodeToString("https://example.com".getBytes())
            + "|"
            + Instant.now().minusSeconds(10)
            + "|"
            + Instant.now().minusSeconds(1);
    redis.opsForValue().set("linklens:cache:expired2", value, Duration.ofMinutes(1));
    assertEquals(410, request("GET", "/s/expired2", "").statusCode());
  }

  @Test
  void actualUniqueViolationRetriesInFreshTransaction() {
    writer.insert(new Mapping("existing", "https://example.com/one", Instant.now(), null));
    var codes = org.mockito.Mockito.mock(CodeGenerator.class);
    org.mockito.Mockito.when(codes.next()).thenReturn("existing", "newcode1");
    var service = new UrlService(repository, writer, cache, codes, Clock.systemUTC(), settings);
    Mapping created = service.create(new UrlInput("https://example.com/two", null));
    assertEquals("newcode1", created.code);
    assertEquals(2, repository.count());
  }

  @Test
  void independentLimiterInstancesShareAtomicWindowAndReset() throws Exception {
    var s =
        new Settings(
            settings.publicBaseUrl(),
            true,
            Duration.ofMinutes(1),
            2,
            2,
            Duration.ofMillis(300),
            settings.rateKeySecret(),
            "");
    var first = new RateLimiter(redis, s);
    var second = new RateLimiter(redis, s);
    first.check("test-client");
    second.check("test-client");
    var error = assertThrows(ApiException.class, () -> first.check("test-client"));
    assertEquals(429, error.status);
    assertEquals(1, error.retryAfter);
    Thread.sleep(350);
    second.check("test-client");
  }

  @Test
  void cacheTtlIsBoundedByLinkLifetime() {
    cache.put(
        new Mapping(
            "ttltest1", "https://example.com", Instant.now(), Instant.now().plusSeconds(3)));
    Long ttl =
        redis.getExpire("linklens:cache:ttltest1", java.util.concurrent.TimeUnit.MILLISECONDS);
    assertNotNull(ttl);
    assertTrue(ttl > 0 && ttl <= 3000);
  }

  @Test
  void httpLimitReturns429WithRetryAfter() throws Exception {
    for (int i = 0; i < 3; i++)
      assertEquals(
          201,
          request("POST", "/api/urls", "{\"destinationUrl\":\"https://example.com\"}")
              .statusCode());
    var denied = request("POST", "/api/urls", "{\"destinationUrl\":\"https://example.com\"}");
    assertEquals(429, denied.statusCode());
    assertTrue(Long.parseLong(denied.headers().firstValue("Retry-After").orElseThrow()) > 0);
  }

  @Test
  void oversizedAndMalformedBodiesAreSafeErrors() throws Exception {
    assertEquals(
        413,
        request(
                "POST",
                "/api/urls",
                "{\"destinationUrl\":\"https://example.com/" + "x".repeat(17000) + "\"}")
            .statusCode());
    assertEquals(400, request("POST", "/api/urls", "{bad json").statusCode());
  }

  @Test
  void cacheOutageStillResolvesFromRealDatabase() {
    var brokenRedis = org.mockito.Mockito.mock(StringRedisTemplate.class);
    org.mockito.Mockito.when(brokenRedis.opsForValue())
        .thenThrow(
            new org.springframework.data.redis.RedisConnectionFailureException("test outage"));
    var failingCache = new MappingCache(brokenRedis, settings, Clock.systemUTC());
    writer.insert(new Mapping("fallback", "https://example.com/fallback", Instant.now(), null));
    var service =
        new UrlService(
            repository, writer, failingCache, new CodeGenerator(), Clock.systemUTC(), settings);
    assertEquals("https://example.com/fallback", service.resolve("fallback").destinationUrl);
  }
}
