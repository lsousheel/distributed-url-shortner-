package dev.linklens;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("linklens")
public record Settings(
    String publicBaseUrl,
    boolean cacheEnabled,
    Duration cacheTtl,
    int fallbackConcurrency,
    int rateLimit,
    Duration rateWindow,
    String rateKeySecret,
    String trustedProxies) {
  public Settings {
    URI base = URI.create(publicBaseUrl);
    if (!java.util.Set.of("http", "https").contains(base.getScheme())
        || base.getHost() == null
        || base.getUserInfo() != null
        || base.getQuery() != null
        || base.getFragment() != null
        || !(base.getPath().isEmpty() || base.getPath().equals("/")))
      throw new IllegalArgumentException("PUBLIC_BASE_URL must be an HTTP(S) origin");
    publicBaseUrl = publicBaseUrl.replaceAll("/$", "");
    if (fallbackConcurrency < 1
        || rateLimit < 1
        || rateWindow.toMillis() < 1
        || cacheTtl.toMillis() < 1
        || rateKeySecret == null
        || rateKeySecret.length() < 32)
      throw new IllegalArgumentException("Invalid LinkLens limits or rate key secret");
  }
}
