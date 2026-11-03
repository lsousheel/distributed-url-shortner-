# Reproducible local measurements

No benchmark has been run. 1,000 successful redirects/s and a 50% latency reduction are hypotheses, not results.

Install k6. Use a dedicated local Compose project/database; never load-test free provider accounts without permission. Keep database, image, instance count, resource limits, dataset, concurrency and duration identical between comparisons. Record CPU, RAM, OS, Docker limits, versions and commit in `ENVIRONMENT` / `RESOURCES`.

Example (POSIX shell, from repository root):

```sh
RATE_LIMIT=10000 docker compose --profile single up --build -d --wait
node load-tests/seed.mjs
cd load-tests
k6 run -e CACHE_MODE=warm -e VUS=5 -e DURATION=30s -e ENVIRONMENT=local -e RESOURCES='record actual CPU/RAM here' redirects.js
```

In PowerShell use `$env:RATE_LIMIT='10000'` before Compose; `k6 -e` arguments work unchanged. The seed refuses remote targets and stops on errors. No URL creation is included in redirect measurements. The warmup populates the dataset before the measured loop. `successful_redirects.rate` reports successful RPS; `successful_redirect_latency` gives success-only p50/p95/p99. `redirect_error_rate` counts every non-302; 429 and 5xx have separate counters. Redirect following is disabled.

For a **cold-start cache** run, first clear only `linklens:cache:*` in your isolated local Redis (not rate-limit keys), then run with `CACHE_MODE=cold`. This measures a cold start followed by warming; it is not an all-misses workload. To measure all misses, use a dataset larger than the number of requests and a unique-code traversal, or disable the cache and label the workload accurately. Never clear shared or hosted Redis.

```sh
# Dedicated local development Redis only:
docker compose exec -T redis sh -c 'redis-cli --scan --pattern "linklens:cache:*" | xargs -r redis-cli UNLINK'
k6 run -e CACHE_MODE=cold -e RESULT_FILE=cold.json redirects.js
```

For cache-disabled comparison, from the repository root:

```sh
CACHE_ENABLED=false docker compose --profile single up -d --force-recreate app
# Then run the same dataset/VUs/duration, CACHE_MODE=disabled, RESULT_FILE=disabled.json.
```

Run `creation.js` separately. A high 429 rate is expected under default creation limits, and must not be counted as throughput success. For a two-instance run stop `app`, start profile `distributed`, set `INSTANCES=2`, and keep all other inputs constant. Use `docker stats --no-stream` to record resources. Repeat runs and report variance; do not select only a favorable sample.

Cache hit rate is **not measured by k6**. On isolated Redis record `INFO stats` `keyspace_hits`/`keyspace_misses` deltas immediately around redirect-only measured traffic; exclude warmup, creation and unrelated clients. Hit rate is hits/(hits+misses); if traffic cannot be isolated, report it unavailable. Report dataset size, duration, resource limits, successful RPS, success latency percentiles, total error rate and counter deltas alongside every result. Keep detailed stats local.
