package dev.linklens;

import java.time.Clock;
import java.util.concurrent.Semaphore;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class UrlService {
  private final MappingRepository repository;
  private final MappingWriter writer;
  private final MappingCache cache;
  private final CodeGenerator codes;
  private final Clock clock;
  private final Semaphore fallback;

  public UrlService(
      MappingRepository repository,
      MappingWriter writer,
      MappingCache cache,
      CodeGenerator codes,
      Clock clock,
      Settings settings) {
    this.repository = repository;
    this.writer = writer;
    this.cache = cache;
    this.codes = codes;
    this.clock = clock;
    this.fallback = new Semaphore(settings.fallbackConcurrency());
  }

  public Mapping create(UrlInput input) {
    input.validate(clock.instant());
    for (int attempt = 0; attempt < 5; attempt++) {
      try {
        return writer.insert(
            new Mapping(codes.next(), input.destinationUrl(), clock.instant(), input.expiresAt()));
      } catch (DataIntegrityViolationException e) {
        // Only PostgreSQL unique violations qualify as collisions. Other integrity errors must not
        // retry.
        Throwable cause = e;
        boolean collision = false;
        while (cause != null) {
          if (cause instanceof java.sql.SQLException sql && "23505".equals(sql.getSQLState()))
            collision = true;
          cause = cause.getCause();
        }
        if (!collision) throw e;
      }
    }
    throw new ApiException(503, "Could not allocate a short code. Please try again.", 1);
  }

  public Mapping resolve(String code) {
    if (!code.matches("[A-Za-z0-9]{8}")) throw new ApiException(404, "Short link not found.");
    Mapping cached = cache.get(code).orElse(null);
    if (cached != null) return requireActive(cached);
    if (!fallback.tryAcquire())
      throw new ApiException(503, "Service is busy. Please try again.", 1);
    try {
      Mapping mapping =
          repository
              .findByCode(code)
              .orElseThrow(() -> new ApiException(404, "Short link not found."));
      requireActive(mapping);
      cache.put(mapping);
      return requireActive(mapping);
    } finally {
      fallback.release();
    }
  }

  private Mapping requireActive(Mapping mapping) {
    if (mapping.expired(clock.instant()))
      throw new ApiException(410, "This short link has expired.");
    return mapping;
  }
}
