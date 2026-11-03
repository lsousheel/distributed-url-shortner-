import http from "k6/http";
import { Counter, Rate, Trend } from "k6/metrics";
import { SharedArray } from "k6/data";

const base = __ENV.BASE_URL || "http://localhost:8080";
const codes = new SharedArray("codes", () =>
  JSON.parse(open(__ENV.DATASET || "./codes.json")),
);
if (!codes.length) throw new Error("Provide a nonempty codes.json dataset");
const successful = new Counter("successful_redirects");
const limited = new Counter("rate_limited_responses");
const serverErrors = new Counter("server_errors");
const errorRate = new Rate("redirect_error_rate");
const successLatency = new Trend("successful_redirect_latency", true);
export const options = {
  vus: Number(__ENV.VUS || 5),
  duration: __ENV.DURATION || "30s",
  maxRedirects: 0,
  summaryTrendStats: ["avg", "p(50)", "p(95)", "p(99)", "max"],
  thresholds: { redirect_error_rate: ["rate<0.01"] },
  tags: {
    cache_mode: __ENV.CACHE_MODE || "warm",
    instances: __ENV.INSTANCES || "1",
  },
};
export function setup() {
  if ((__ENV.CACHE_MODE || "warm") === "warm")
    for (const code of codes) {
      const response = http.get(`${base}/s/${code}`, {
        redirects: 0,
        tags: { phase: "warmup" },
      });
      if (response.status !== 302)
        throw new Error(
          "Warmup failed; verify dataset and service before benchmarking",
        );
    }
}
export default function () {
  const code = codes[(__VU * 997 + __ITER) % codes.length];
  const response = http.get(`${base}/s/${code}`, {
    redirects: 0,
    tags: { phase: "measured" },
  });
  const ok = response.status === 302 && !!response.headers.Location;
  successful.add(ok ? 1 : 0);
  limited.add(response.status === 429 ? 1 : 0);
  serverErrors.add(response.status >= 500 ? 1 : 0);
  errorRate.add(!ok);
  if (ok) successLatency.add(response.timings.duration);
}
export function handleSummary(data) {
  return {
    [__ENV.RESULT_FILE || "redirect-results.json"]: JSON.stringify(
      {
        date: new Date().toISOString(),
        environment: __ENV.ENVIRONMENT || "UNRECORDED",
        resources: __ENV.RESOURCES || "UNRECORDED",
        instances: __ENV.INSTANCES || "1",
        datasetSize: codes.length,
        duration: options.duration,
        vus: options.vus,
        cacheMode: __ENV.CACHE_MODE || "warm",
        cacheHitRate:
          "Not measured by this client; collect Redis INFO deltas locally.",
        metrics: data.metrics,
      },
      null,
      2,
    ),
  };
}
