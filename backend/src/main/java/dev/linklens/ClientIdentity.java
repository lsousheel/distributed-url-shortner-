package dev.linklens;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
public class ClientIdentity {
  private final Set<String> trusted = new HashSet<>();

  public ClientIdentity(Settings settings) {
    for (String ip : settings.trustedProxies().split(","))
      if (!ip.isBlank()) trusted.add(normalize(ip.trim()));
  }

  public String address(HttpServletRequest request) {
    String peer = normalize(request.getRemoteAddr());
    if (!trusted.contains(peer)) return peer;
    String header = request.getHeader("X-Forwarded-For");
    if (header == null || header.length() > 2048) return peer;
    String[] chain = header.split(",");
    // Walk from the trusted socket peer toward the client, stopping at the first untrusted hop.
    for (int i = chain.length - 1; i >= 0 && trusted.contains(peer); i--) {
      try {
        peer = normalize(chain[i].trim());
      } catch (IllegalArgumentException e) {
        return normalize(request.getRemoteAddr());
      }
    }
    return peer;
  }

  private static String normalize(String value) {
    if (!value.matches("[0-9a-fA-F:.]+"))
      throw new IllegalArgumentException("Expected a numeric proxy address");
    try {
      return InetAddress.getByName(value).getHostAddress();
    } catch (Exception e) {
      throw new IllegalArgumentException("Invalid proxy address");
    }
  }
}
