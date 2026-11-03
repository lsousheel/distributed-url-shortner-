package dev.linklens;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class UrlInputTest {
  private final Instant now = Instant.parse("2026-01-01T00:00:00Z");

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(
      strings = {
        "ftp://example.com",
        "javascript:alert(1)",
        "https:///missing",
        "/relative",
        "https://u:p@example.com",
        "https://example.com/ bad",
        "https://example.com:99999",
        "https://example.com/\r\nheader"
      })
  void rejectsInvalid(String value) {
    assertThrows(ApiException.class, () -> new UrlInput(value, null).validate(now));
  }

  @Test
  void acceptsHttpAndFutureExpiration() {
    new UrlInput("https://example.com/path?q=x#fragment", now.plusSeconds(1)).validate(now);
    new UrlInput("http://localhost:8080", null).validate(now);
  }

  @Test
  void rejectsTooLongAndPastOrEqualExpiration() {
    assertThrows(
        ApiException.class,
        () -> new UrlInput("https://example.com/" + "x".repeat(2048), null).validate(now));
    assertThrows(ApiException.class, () -> new UrlInput("https://example.com", now).validate(now));
    assertThrows(
        ApiException.class,
        () -> new UrlInput("https://example.com", now.minusSeconds(1)).validate(now));
  }

  @Test
  void generatedCodesUseEightBase62Characters() {
    var generator = new CodeGenerator();
    for (int i = 0; i < 1000; i++) assertTrue(generator.next().matches("[A-Za-z0-9]{8}"));
  }
}
