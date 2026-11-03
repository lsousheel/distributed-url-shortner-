package dev.linklens;

import java.util.Map;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class Errors {
  @ExceptionHandler(ApiException.class)
  ResponseEntity<Map<String, Object>> api(ApiException e) {
    var response = ResponseEntity.status(e.status).cacheControl(CacheControl.noStore());
    if (e.retryAfter > 0) response.header("Retry-After", Long.toString(e.retryAfter));
    return response.body(Map.of("status", e.status, "message", e.getMessage()));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<Map<String, Object>> input(Exception e) {
    return api(new ApiException(400, "Invalid request. Check the URL and expiration timestamp."));
  }

  @ExceptionHandler(NoResourceFoundException.class)
  ResponseEntity<Map<String, Object>> missing(Exception e) {
    return api(new ApiException(404, "Resource not found."));
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  ResponseEntity<Map<String, Object>> method(Exception e) {
    return api(new ApiException(405, "Method not supported."));
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<Map<String, Object>> unavailable(Exception e) {
    return api(new ApiException(503, "Service is temporarily unavailable. Please try again.", 2));
  }
}
