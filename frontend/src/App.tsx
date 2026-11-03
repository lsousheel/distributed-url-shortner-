import { useEffect, useState, type FormEvent } from "react";

type Result = {
  code: string;
  shortUrl: string;
  destinationUrl: string;
  createdAt: string;
  expiresAt: string | null;
};
const flows = {
  "Cache hit": {
    path: ["Browser", "Spring Boot", "Redis", "302 redirect"],
    status: "302 · Found",
    text: "Redis has the mapping. The application checks its expiration and sends the destination in the Location header. PostgreSQL is not queried.",
  },
  "Cache miss": {
    path: ["Browser", "Spring Boot", "Redis miss", "PostgreSQL", "Cache + 302"],
    status: "302 · Found",
    text: "The application reads PostgreSQL, checks expiration, and caches the valid mapping. Cache lifetime is capped by the remaining link lifetime.",
  },
  "Expired link": {
    path: ["Browser", "Spring Boot", "Redis or PostgreSQL", "410 expired"],
    status: "410 · Gone",
    text: "A retained mapping whose expiration has passed returns 410. This check also runs on cache hits. No destination redirect is sent.",
  },
  "Unknown code": {
    path: [
      "Browser",
      "Spring Boot",
      "Redis miss",
      "Database miss",
      "404 unknown",
    ],
    status: "404 · Not found",
    text: "Neither store has this code. The application returns a safe error response. Unknown codes are not cached in this version.",
  },
  "Cache unavailable": {
    path: [
      "Browser",
      "Spring Boot",
      "Redis unavailable",
      "PostgreSQL",
      "302 redirect",
    ],
    status: "302 · If database available",
    text: "Short Redis timeouts and a two-second local cooldown limit repeated cache failures. A bounded database fallback serves the link; saturation or database failure returns 503.",
  },
};
type Scenario = keyof typeof flows;
function Flow({ nodes }: { nodes: string[] }) {
  return (
    <div className="flow">
      {nodes.map((node, i) => (
        <div className="flow-part" key={node}>
          <span className="flow-node">{node}</span>
          {i < nodes.length - 1 && (
            <span className="arrow" aria-hidden="true">
              →
            </span>
          )}
        </div>
      ))}
    </div>
  );
}

export default function App() {
  const [url, setUrl] = useState("");
  const [preset, setPreset] = useState("never");
  const [custom, setCustom] = useState("");
  const [busy, setBusy] = useState(false);
  const [slow, setSlow] = useState(false);
  const [error, setError] = useState("");
  const [result, setResult] = useState<Result | null>(null);
  const [copied, setCopied] = useState("");
  const [scenario, setScenario] = useState<Scenario>("Cache miss");
  useEffect(() => {
    if (!busy) {
      setSlow(false);
      return;
    }
    const timer = setTimeout(() => setSlow(true), 5000);
    return () => clearTimeout(timer);
  }, [busy]);
  async function submit(event: FormEvent) {
    event.preventDefault();
    setError("");
    setCopied("");
    setResult(null);
    let destination: URL;
    try {
      destination = new URL(url);
      if (
        !["https:", "http:"].includes(destination.protocol) ||
        !destination.hostname ||
        destination.username ||
        destination.password ||
        url.length > 2048
      )
        throw Error();
    } catch {
      setError("Enter a valid HTTP or HTTPS URL without embedded credentials.");
      return;
    }
    const expiresAt =
      preset === "never"
        ? null
        : preset === "custom"
          ? new Date(custom)
          : new Date(Date.now() + Number(preset) * 3600000);
    if (
      expiresAt &&
      (!Number.isFinite(expiresAt.getTime()) ||
        expiresAt.getTime() <= Date.now())
    ) {
      setError("Choose an expiration in the future.");
      return;
    }
    setBusy(true);
    try {
      const response = await fetch("/api/urls", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          destinationUrl: url,
          expiresAt: expiresAt?.toISOString() ?? null,
        }),
        signal: AbortSignal.timeout(90000),
      });
      const data = await response.json().catch(() => null);
      if (!response.ok)
        throw Error(
          response.status === 429
            ? `Creation limit reached. Try again in ${response.headers.get("Retry-After") || "a few"} seconds.`
            : data?.message ||
                "The service may be waking up. Please try again shortly.",
        );
      setResult(data);
    } catch (e) {
      setError(
        e instanceof Error && !["TimeoutError", "TypeError"].includes(e.name)
          ? e.message
          : "The service is taking longer than expected or is unreachable. A timed-out request may still have created a link. Try again shortly.",
      );
    } finally {
      setBusy(false);
    }
  }
  async function copy() {
    try {
      await navigator.clipboard.writeText(result!.shortUrl);
      setCopied("Copied!");
    } catch {
      setCopied("Copy unavailable. Select the link to copy it manually.");
    }
  }
  const selected = flows[scenario];
  return (
    <>
      <header className="site-header">
        <a className="brand" href="#">
          <span className="brand-icon" aria-hidden="true">
            ↗
          </span>
          LinkLens<span className="brand-dot">.</span>
        </a>
        <nav aria-label="Main navigation">
          <a href="#explore">Explore the system</a>
          <a href="#architecture">Architecture</a>
          <a href="#project">
            Project notes <span aria-hidden="true">↗</span>
          </a>
        </nav>
      </header>
      <main>
        <section className="hero" id="shorten">
          <div className="hero-copy">
            <div className="creator-intro">
              <span>Made by <strong>Sousheel Reddy</strong></span>
              <a href="https://sousheel-portfolio.vercel.app/" target="_blank" rel="noopener noreferrer">Visit my portfolio ↗</a>
            </div>
            <div className="eyebrow">
              <span className="tiny-line" /> A SMALL LINK. A COMPLETE SYSTEM.
            </div>
            <h1>
              Shorten the link.
              <br />
              <span>See the bigger picture.</span>
            </h1>
            <p className="lead">
              A URL shortener with the backend in focus.
              <br className="desktop-break" /> Create a link, then explore the
              engineering behind it.
            </p>
            <div className="tech-tags">
              <span>Java + Spring Boot</span>
              <span>PostgreSQL</span>
              <span>Redis</span>
            </div>
          </div>
          <aside className="hero-aside" aria-label="Project introduction">
            <div className="orbit">
              <span>↗</span>
              <i className="orbit-dot" />
            </div>
            <p>
              Simple on the surface.
              <br />
              Thoughtful underneath.
            </p>
            <span className="mono">A FULL-STACK ENGINEERING PROJECT</span>
          </aside>
        </section>
        <section className="shortener panel" aria-labelledby="form-title">
          <div className="panel-heading">
            <div>
              <span className="section-index">01 / CREATE</span>
              <h2 id="form-title">Give your link a little less length.</h2>
            </div>
            <span className="pill">No account needed</span>
          </div>
          <form onSubmit={submit}>
            <label htmlFor="destination">Destination URL</label>
            <div className="input-row">
              <span className="input-icon" aria-hidden="true">
                ↗
              </span>
              <input
                id="destination"
                type="url"
                placeholder="https://example.com/something-worth-sharing"
                value={url}
                onChange={(e) => setUrl(e.target.value)}
                required
                maxLength={2048}
                aria-describedby="url-hint"
              />
              <button className="primary" disabled={busy}>
                {busy ? "Creating your link…" : "Shorten link"}{" "}
                <span aria-hidden="true">↗</span>
              </button>
            </div>
            <div className="form-bottom">
              <div className="expiration">
                <label htmlFor="expiration">Expires</label>
                <select
                  id="expiration"
                  value={preset}
                  onChange={(e) => setPreset(e.target.value)}
                >
                  <option value="never">Never</option>
                  <option value="1">In 1 hour</option>
                  <option value="24">In 1 day</option>
                  <option value="168">In 7 days</option>
                  <option value="custom">Custom date & time</option>
                </select>
                {preset === "custom" && (
                  <>
                    <label className="sr-only" htmlFor="custom">
                      Custom expiration
                    </label>
                    <input
                      id="custom"
                      type="datetime-local"
                      required
                      value={custom}
                      onChange={(e) => setCustom(e.target.value)}
                    />
                  </>
                )}
              </div>
              <p id="url-hint">HTTP or HTTPS only. Up to 2,048 characters.</p>
            </div>
          </form>
          {slow && (
            <p role="status" className="notice">
              Still connecting. A free hosting instance can take about a minute
              to wake up.
            </p>
          )}
          {error && (
            <p role="alert" className="error">
              {error}
            </p>
          )}
          {result && (
            <div className="result" aria-live="polite">
              <div className="result-top">
                <span className="eyebrow">YOUR LINK IS READY</span>
                <span className="pill">Saved to PostgreSQL</span>
              </div>
              <div className="result-link">
                <a
                  href={result.shortUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                >
                  {result.shortUrl}
                </a>
                <button className="secondary" onClick={copy}>
                  Copy link
                </button>
                <a
                  className="open-link"
                  href={result.shortUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                >
                  Open ↗
                </a>
              </div>
              <p className="destination">
                Destination: {result.destinationUrl}
              </p>
              <p>
                Expires:{" "}
                {result.expiresAt
                  ? new Date(result.expiresAt).toLocaleString()
                  : "Never"}
              </p>
              <p role="status">{copied}</p>
              <details open>
                <summary>What happened to my request?</summary>
                <p className="muted">
                  Implemented code path explained below; this is not a measured
                  trace.
                </p>
                <Flow
                  nodes={[
                    "Validate input",
                    "Shared rate limit",
                    "Generate code",
                    "Persist mapping",
                    "Return link",
                  ]}
                />
              </details>
            </div>
          )}
        </section>
        <div className="section-divider">
          <span>SMALL INTERFACE</span>
          <span className="divider-line" />
          <span>REAL BACKEND</span>
        </div>
        <section id="explore" className="explore">
          <div className="section-intro">
            <span className="section-index">02 / UNDER THE HOOD</span>
            <h2>One click. A few smart decisions.</h2>
            <p>
              Follow a short link through the system.
              <br />
              Choose a scenario to see what changes.
            </p>
            <div className="simulation-label">
              <span aria-hidden="true">◈</span> Interactive simulation{" "}
              <small>Illustrative, not live telemetry</small>
            </div>
          </div>
          <div className="simulation panel">
            <div
              className="scenario-tabs"
              role="group"
              aria-label="Redirect scenarios"
            >
              {(Object.keys(flows) as Scenario[]).map((name) => (
                <button
                  key={name}
                  aria-pressed={scenario === name}
                  onClick={() => setScenario(name)}
                >
                  {name}
                </button>
              ))}
            </div>
            <div className="scenario-body" key={scenario}>
              <div className="scenario-title">
                <h3>{scenario}</h3>
                <span className="mono">{selected.status}</span>
              </div>
              <Flow nodes={selected.path} />
              <p>{selected.text}</p>
              <div className="note">
                Cache expiration clears a temporary copy. Link expiration
                decides whether a redirect is allowed.
              </div>
            </div>
          </div>
        </section>
        <section id="architecture" className="architecture">
          <div className="section-heading">
            <div>
              <span className="section-index">03 / THE BLUEPRINT</span>
              <h2>One image. Two ways to run it.</h2>
            </div>
            <p>
              The hosted setup stays small.
              <br />
              The local setup makes distribution tangible.
            </p>
          </div>
          <div className="architecture-grid">
            <article className="panel architecture-card">
              <div className="card-title">
                <span className="mini-icon">☁</span>
                <h3>Hosted demo</h3>
                <span className="pill">Single app instance</span>
              </div>
              <div className="diagram">
                <div className="diagram-node">
                  Browser <small>Same-origin requests</small>
                </div>
                <span className="down-arrow">↓</span>
                <div className="diagram-node emphasized">
                  Render · one application
                  <small>React static assets + Spring Boot</small>
                </div>
                <span className="down-arrow">↓</span>
                <div className="diagram-pair">
                  <div className="diagram-node">
                    Neon<small>PostgreSQL · persistence</small>
                  </div>
                  <div className="diagram-node">
                    Upstash<small>Redis · cache + limits</small>
                  </div>
                </div>
              </div>
              <p>
                A single Docker container serves the interface, API, and
                redirects. This topology is not multi-instance.
              </p>
            </article>
            <article className="panel architecture-card">
              <div className="card-title">
                <span className="mini-icon">▤</span>
                <h3>Local distributed demo</h3>
                <span className="pill">2 instances</span>
              </div>
              <div className="diagram">
                <div className="diagram-node">Browser / load generator</div>
                <span className="down-arrow">↓</span>
                <div className="diagram-node">
                  Nginx <small>Round-robin routing</small>
                </div>
                <span className="down-arrow">↓</span>
                <div className="diagram-pair">
                  <div className="diagram-node emphasized">Spring Boot A</div>
                  <div className="diagram-node emphasized">Spring Boot B</div>
                </div>
                <span className="down-arrow">↓</span>
                <div className="diagram-pair">
                  <div className="diagram-node">Shared PostgreSQL</div>
                  <div className="diagram-node">Shared Redis</div>
                </div>
              </div>
              <p>
                Both instances see the same links and creation counters. Nginx
                can route around a failed instance; in-flight requests may fail.
              </p>
            </article>
          </div>
          <div className="working-diagrams">
            <figure className="panel working-diagram">
              <figcaption>
                <h3>How the hosted system fits together</h3>
                <p>Render runs one Docker container with Spring Boot. It delivers the React files to your browser and handles API requests. Neon PostgreSQL stores each short code and its destination; Upstash Redis caches lookups and tracks creation limits.</p>
                <p>The React files are packaged in the container, but the React interface runs in your browser.</p>
              </figcaption>
              <a className="diagram-image-link" href="/diagrams/hosted-architecture.png" target="_blank" rel="noopener noreferrer" aria-label="Open hosted architecture diagram at full size">
                <img src="/diagrams/hosted-architecture.png" alt="Browser connects to Spring Boot on Render, which serves React files and connects to Neon PostgreSQL and Upstash Redis." width="1012" height="1414" loading="lazy" />
                <span>Open full-size diagram ↗</span>
              </a>
            </figure>
            <figure className="panel working-diagram">
              <figcaption>
                <h3>From a long URL to a short link</h3>
                <p>The form sends POST /api/urls. Spring Boot checks the URL and expiration, applies the shared Redis rate limit, and generates a random short code. PostgreSQL enforces unique codes; a collision triggers a bounded retry. A successful save returns the short URL for you to copy.</p>
                <p>Reading the flowchart: the implementation validates input before checking the rate limit. Invalid input returns 400, the creation limit returns 429, and an unavailable rate limiter returns 503.</p>
              </figcaption>
              <a className="diagram-image-link" href="/diagrams/short-link-flow.png" target="_blank" rel="noopener noreferrer" aria-label="Open short-link creation flowchart at full size">
                <img src="/diagrams/short-link-flow.png" alt="Short-link creation flow from the React form through validation, Redis limits, code generation, PostgreSQL persistence and a copyable result, including error and collision paths." width="1912" height="1640" loading="lazy" />
                <span>Open full-size diagram ↗</span>
              </a>
            </figure>
          </div>
          <div className="concepts">
            <div>
              <h3>Image → container → instance</h3>
              <p>
                An image is the packaged application. A container runs that
                image. Each running backend is an application instance.
              </p>
            </div>
            <div>
              <h3>Shared state, consistent answers</h3>
              <p>
                PostgreSQL owns the mappings. Redis shares cached reads and rate
                limits, so switching instances preserves state.
              </p>
            </div>
            <div>
              <h3>Distribution has boundaries</h3>
              <p>
                One database and one Redis service remain shared failure points.
                More app instances do not remove those dependencies.
              </p>
            </div>
          </div>
        </section>
        <section id="project" className="project panel">
          <div>
            <span className="section-index">04 / ENGINEERING NOTES</span>
            <h2>
              Built to work.
              <br /> Designed to explain.
            </h2>
            <p>By Sousheel Reddy Lachagari</p>
            <span className="status-label">
              Full-stack application · free cloud hosting
            </span>
          </div>
          <div className="notes-grid">
            <article>
              <h3>Correctness first</h3>
              <p>
                Eight-character Base62 codes from SecureRandom. A database
                uniqueness constraint and bounded transaction-safe retries
                handle collisions.
              </p>
            </article>
            <article>
              <h3>Fast paths, honest limits</h3>
              <p>
                Cache-aside redirects, expiration checks, and atomic Redis
                creation limits. Shared networks can share an IP quota; fixed
                windows allow boundary bursts.
              </p>
            </article>
            <article>
              <h3>Reproducible by design</h3>
              <p>
                Flyway migrations, Docker Compose, backend integration tests,
                frontend tests, a browser smoke test, and CI build checks are
                included.
              </p>
            </article>
            <article>
              <h3>Room to grow</h3>
              <p>
                Mappings are immutable. Abuse reporting, moderation, accounts,
                link deletion, and highly available data services are future
                work.
              </p>
            </article>
          </div>
        </section>
        <section className="performance" id="performance">
          <div>
            <span className="section-index">05 / MEASURE, THEN CLAIM</span>
            <h2>
              Performance is a question.
              <br />
              Benchmarks are the answer.
            </h2>
            <p className="muted">
              Reproducible k6 workloads are included in <code>load-tests/</code>
              .<br />
              Run them locally with the workload and resources recorded.
            </p>
          </div>
          <div className="benchmark panel">
            <span className="pill">Not benchmarked yet</span>
            <dl>
              <div>
                <dt>Throughput</dt>
                <dd>Successful redirects per second</dd>
              </div>
              <div>
                <dt>p50 / p95 / p99</dt>
                <dd>Latency at each percentile</dd>
              </div>
              <div>
                <dt>Cache hit rate</dt>
                <dd>Share of reads served from cache</dd>
              </div>
              <div>
                <dt>Error rate</dt>
                <dd>Failed responses / all requests</dd>
              </div>
            </dl>
            <p>
              1,000 redirects/sec and 50% lower latency are investigation
              targets, not measured results.
            </p>
          </div>
        </section>
      </main>
      <footer>
        <a className="brand" href="#">
          LinkLens<span className="brand-dot">.</span>
        </a>
        <p>Built by Sousheel Reddy Lachagari</p>
        <a href="#shorten">Back to the shortener ↑</a>
      </footer>
    </>
  );
}
