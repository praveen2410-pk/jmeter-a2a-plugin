# Release Notes — JMeter A2A Protocol Plugin v1.1.1

**Release Date:** 2026-12-30  
**Compatibility:** Apache JMeter 5.6.3+ | Java 17+

## What's New in v1.1.1

- **A2A Protocol & Sampler Reliability Fixes (`A2ASampler`):**
  - Stops caching malformed Agent Card JSON/HTML responses.
  - URL-encodes REST `taskId` path segments and prevents `/v1/v1/` double prefixes.
  - Sends `Content-Type: application/a2a+json` for HTTP+JSON REST binding per A2A v1.0.1.
  - Handles IPv6 loopback (`::1` / `[::1]`) remote-proxy URL rewrites.
  - Adds `JMeterContext` null checks in card cache helpers and clears stale `A2A_CONTEXT_ID` variables.
  - Keeps `TTFT` as `N/A` (`-1`) when status-only SSE streams emit no text tokens.
  - Strips repeated trailing slashes and replaces deprecated `new URL()` with `URI.create().toURL()`.
- **CSV Export & Locale Fixes:** Per-file locking and formula-injection escaping in `A2ACsvExporter`; `Locale.ROOT` formatting/role matching and rounded averages in `A2AWorkflowListener` and `A2AResponseParser`.
- **Dependencies, CI & Docs:** Bumped `jackson-databind` to `2.18.13` (CVE-2026-110879), `junit-jupiter` to `5.14.5`, Maven plugins (`compiler 3.16.0` with `<release>17</release>`, `surefire 3.6.1`), and GitHub Actions; added `.github/workflows/ci.yml` and `.github/dependabot.yml`; updated `SECURITY.md`, `README.md`, `docs/index.html`, and removed a duplicate sample image.
- **Expanded Tests:** 29/29 unit, integration, and sample-plan validation tests passing.

## Installation

1. Download `jmeter-a2a-plugin-1.1.1.jar` from the GitHub Release assets (or build with `mvn clean package`).
2. Copy `jmeter-a2a-plugin-1.1.1.jar` into `$JMETER_HOME/lib/ext/` (remove any earlier `1.0.x` / `1.1.0` JARs).
3. Restart JMeter.
