import http from "k6/http";
import { Counter, Rate } from "k6/metrics";
const created = new Counter("successful_creations");
const limited = new Counter("rate_limited_responses");
const errors = new Rate("unexpected_error_rate");
export const options = {
  vus: Number(__ENV.VUS || 1),
  duration: __ENV.DURATION || "10s",
  maxRedirects: 0,
  summaryTrendStats: ["p(50)", "p(95)", "p(99)"],
};
export default function () {
  const response = http.post(
    `${__ENV.BASE_URL || "http://localhost:8080"}/api/urls`,
    JSON.stringify({ destinationUrl: "https://example.com/benchmark" }),
    { headers: { "Content-Type": "application/json" }, redirects: 0 },
  );
  created.add(response.status === 201 ? 1 : 0);
  limited.add(response.status === 429 ? 1 : 0);
  errors.add(![201, 429].includes(response.status));
}
