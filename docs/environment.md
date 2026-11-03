# Environment variables

Spring reads process environment variables. `.env` is read automatically by Docker Compose, **not** by `java -jar` or Maven. Export variables in the shell for native development. Never place credentials in `VITE_*` or client source.

| Variable               | Local default                               | Purpose                                                    |
| ---------------------- | ------------------------------------------- | ---------------------------------------------------------- |
| `PORT`                 | `8080`                                      | Listening port; Render assigns this                        |
| `PUBLIC_BASE_URL`      | `http://localhost:8080`                     | Trusted absolute origin, no path/query/credentials         |
| `DATABASE_URL`         | `jdbc:postgresql://localhost:5432/linklens` | JDBC URL; hosted use `?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory`                |
| `DATABASE_USER`        | `linklens`                                  | PostgreSQL role                                            |
| `DATABASE_PASSWORD`    | local example                               | PostgreSQL secret                                          |
| `REDIS_HOST`           | `localhost`                                 | TCP hostname, not REST URL                                 |
| `REDIS_PORT`           | `6379`                                      | Provider TCP port                                          |
| `REDIS_USERNAME`       | `default`                                   | Redis ACL user                                             |
| `REDIS_PASSWORD`       | empty                                       | Redis password, not REST bearer token                      |
| `REDIS_TLS`            | `false`                                     | Must be `true` for Upstash                                 |
| `CACHE_ENABLED`        | `true`                                      | Disable only for comparisons/troubleshooting               |
| `CACHE_TTL`            | `PT10M`                                     | ISO-8601 duration; actual TTL also capped by expiration    |
| `FALLBACK_CONCURRENCY` | `8`                                         | Maximum concurrent database redirect reads per instance    |
| `RATE_LIMIT`           | `20`                                        | Valid creation attempts per IP window                      |
| `RATE_WINDOW`          | `PT1M`                                      | ISO-8601 fixed-window duration                             |
| `RATE_KEY_SECRET`      | local-only example                          | At least 32 characters, random and shared across instances |
| `TRUSTED_PROXIES`      | empty                                       | Exact numeric trusted peer addresses, comma-separated      |

Local Compose overrides database/Redis hosts to its service names. It passes public base URL, cache switch, rate limit and secret from `.env`; other tuning variables can be added explicitly to its environment block. Do not run both application profiles at once: both publish localhost:8080. The distributed demo reserves subnet `172.29.113.0/24`; if this conflicts with your network, change both the subnet and trusted Nginx address together.
