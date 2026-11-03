package dev.linklens;

import java.net.URI;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;

public record UrlInput(String destinationUrl, Instant expiresAt) {
  public void validate(Instant now) {
    if (destinationUrl == null || destinationUrl.length() > 2048 || destinationUrl.isBlank())
      throw new ApiException(400, "Enter an HTTP or HTTPS URL of at most 2048 characters.");
    try {
      URI uri = new URI(destinationUrl);
      if (uri.getScheme() == null
          || !Set.of("http", "https").contains(uri.getScheme().toLowerCase(Locale.ROOT))
          || uri.getHost() == null
          || uri.getUserInfo() != null
          || uri.getPort() > 65535
          || destinationUrl.chars().anyMatch(c -> c <= 32 || c == 127)) throw new Exception();
    } catch (Exception e) {
      throw new ApiException(
          400, "Enter an absolute HTTP or HTTPS URL with a host and no embedded credentials.");
    }
    if (expiresAt != null && !expiresAt.isAfter(now))
      throw new ApiException(400, "Expiration must be in the future.");
  }
}
