package dev.linklens;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "url_mapping")
public class Mapping {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  @Column(nullable = false, length = 8, unique = true, updatable = false)
  String code;

  @Column(name = "destination_url", nullable = false, length = 2048, updatable = false)
  String destinationUrl;

  @Column(name = "created_at", nullable = false, updatable = false)
  Instant createdAt;

  @Column(name = "expires_at", updatable = false)
  Instant expiresAt;

  protected Mapping() {}

  Mapping(String code, String destinationUrl, Instant createdAt, Instant expiresAt) {
    this.code = code;
    this.destinationUrl = destinationUrl;
    this.createdAt = createdAt;
    this.expiresAt = expiresAt;
  }

  boolean expired(Instant now) {
    return expiresAt != null && !expiresAt.isAfter(now);
  }
}
