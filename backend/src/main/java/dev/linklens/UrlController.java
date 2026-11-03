package dev.linklens;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.*;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
public class UrlController {
  private final UrlService urls;
  private final RateLimiter limiter;
  private final ClientIdentity identity;
  private final Settings settings;
  private final Clock clock;

  public UrlController(
      UrlService urls,
      RateLimiter limiter,
      ClientIdentity identity,
      Settings settings,
      Clock clock) {
    this.urls = urls;
    this.limiter = limiter;
    this.identity = identity;
    this.settings = settings;
    this.clock = clock;
  }

  public record CreatedUrl(
      String code, String shortUrl, String destinationUrl, Instant createdAt, Instant expiresAt) {}

  @PostMapping("/api/urls")
  public ResponseEntity<CreatedUrl> create(
      @RequestBody UrlInput input, HttpServletRequest request) {
    input.validate(clock.instant());
    limiter.check(identity.address(request));
    Mapping mapping = urls.create(input);
    String shortUrl = settings.publicBaseUrl() + "/s/" + mapping.code;
    return ResponseEntity.created(URI.create(shortUrl))
        .cacheControl(CacheControl.noStore())
        .body(
            new CreatedUrl(
                mapping.code,
                shortUrl,
                mapping.destinationUrl,
                mapping.createdAt,
                mapping.expiresAt));
  }

  @GetMapping("/s/{code}")
  public ResponseEntity<Void> redirect(@PathVariable String code) {
    return ResponseEntity.status(302)
        .location(URI.create(urls.resolve(code).destinationUrl))
        .cacheControl(CacheControl.noStore())
        .build();
  }

  // Liveness only: no connection details, metrics or dependency probes on the public endpoint.
  @GetMapping("/healthz")
  public Map<String, String> health() {
    return Map.of("status", "UP");
  }
}
