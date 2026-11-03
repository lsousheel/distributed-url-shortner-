package dev.linklens;

public class ApiException extends RuntimeException {
  final int status;
  final long retryAfter;

  ApiException(int status, String message) {
    this(status, message, 0);
  }

  ApiException(int status, String message, long retryAfter) {
    super(message);
    this.status = status;
    this.retryAfter = retryAfter;
  }
}
