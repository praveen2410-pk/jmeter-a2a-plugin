# Changelog

All notable changes to this project will be documented in this file.

## [1.1.1] - 2026-12-30

### Fixed
- `A2ASampler`: Stopped caching malformed Agent Card JSON/HTML responses, URL-encoded REST `taskId` path segments, prevented `/v1/v1/` double prefixes in REST URLs, switched REST binding `Content-Type` to `application/a2a+json` (A2A v1.0.1), handled IPv6 loopback (`::1` / `[::1]`) proxy rewrites, null-checked `JMeterContext` in card cache helpers, cleared stale `A2A_CONTEXT_ID` variables, kept `ttftMs` as `-1` (`N/A`) on status-only SSE streams, stripped repeated trailing slashes, and replaced deprecated `new URL()` with `URI.create().toURL()`.
- `A2ACsvExporter`: Replaced the global lock with per-file locks and neutralized leading spreadsheet formula characters (`=`, `+`, `-`, `@`).
- `A2AWorkflowListener` & `A2AResponseParser`: Used `Locale.ROOT` for summary formatting and role matching, and rounded average workflow/TTFT stats.

### Changed
- Updated `jackson-databind` to `2.18.13` (CVE-2026-110879), `junit-jupiter` to `5.14.5`, `maven-compiler-plugin` to `3.16.0` (`<release>17</release>`), and `maven-surefire-plugin` to `3.6.1`.
- Upgraded GitHub Actions (`checkout@v7`, `setup-java@v6`, `github-script@v9`, `action-gh-release@v3`), added PR/push CI workflow (`.github/workflows/ci.yml`), and added weekly Dependabot config (`.github/dependabot.yml`).
- Updated `SECURITY.md`, `README.md`, `docs/index.html`, and removed duplicate `sample/Code_Generated_Image 3.png`.

### Tests
- Added `A2ASamplerIntegrationTest`, `A2ACsvExporterTest`, `SampleTestPlanValidationTest`, and expanded `A2AResponseParserTest` and `A2ASamplerCardDiscoveryTest` (29/29 passing).

## [1.1.0] - 2026-12-09

### Added
- Automatic `SendStreamingMessage` SSE streaming when the Agent Card declares `capabilities.streaming: true`, with `GetTask` polling fallback when `Non-blocking` (`returnImmediately = true`) is checked or an SSE stream returns a non-terminal `WORKING` task.
- Simplified 2-tab `A2ASamplerGui` (**Basic** and **Advanced**) with a medium resizable multi-line Prompt box (`-` / `+` height controls), removing the separate `A2A Agent Defaults` config element.
- Included updated [`sample/sampledesign.jmx`](sample/sampledesign.jmx) and sample `.jtl` / `.csv` results in `sample/`.

### Fixed
- Reconstructed A2A rows in `A2AWorkflowListener` when reloading `.jtl` files: flattened sub-result rows (`AC - ...`, `SM - ...`, `TT - GetTask Poll #N`) now merge back into their parent sample row instead of appearing as separate `N/A` rows, restoring `Agent Card (ms)`, `Send Message (ms)`, `TTFT (ms)`, `Polls`, `Task Polling (ms)`, `Response Type`, `Task State`, `Protocol`, and `Outcome`.
- Fixed `A2AWorkflowListener` always instantiating `A2AWorkflowCollector` as its test element model.
- Added fast failure guard when a non-terminal task has no `id` for `GetTask` polling, recognized `artifactUpdate` (`lastChunk: true`) as a terminal SSE frame, cleared stale `A2A_TASK_ID` variables, prevented JSON `"null"` strings in `A2AResponseParser`, and stripped legacy `.jmx` sampler properties on save.

## [1.0.2] - 2026-12-09

### Added
- `SendStreamingMessage` SSE streaming mode across v1.0 JSON-RPC, v0.3 JSON-RPC (`message/stream`), and v1.0 REST (`/v1/message:stream`) with TTFT (`TTFT (ms)`) measurement.
- Multi-turn correlation: `Context ID` / `Task ID` sampler inputs and JMeter variable exports (`A2A_CONTEXT_ID`, `A2A_TASK_ID`, `A2A_TASK_STATE`, `A2A_RESPONSE_TEXT`, and stage timings).
- Custom request headers (`X-API-Key`, tenant headers, or custom `Authorization`) and `A2A Agent Defaults` (`A2AConfigElement` / `A2AConfigGui`).
- Headless non-GUI (`jmeter -n`) stage metrics CSV export via `A2AWorkflowCollector` and `-Ja2a.metrics.csv`, plus GUI CSV export button.

### Improved
- Matched `supportedInterfaces` by `protocolBinding` and `protocolVersion`, bounded listener table rows to `5000`, removed duplicate `jmeter-a2a-plugin/` directory, and cleaned `sample/sampledesign.jmx`.

## [1.0.1] - 2026-12-09

### Fixed
- Added `Thread / User` and `Loop` columns to `A2AWorkflowListener` for multi-user and multi-loop runs (#2).

### Improved
- Captured JMeter thread name and loop iteration in `A2ASampler` / `A2ASampleResult` and added `A2AWorkflowListenerTest`.

## [1.0.0] - 2026-12-08

### Added
- `A2ASampler` and `A2ASamplerGui` supporting A2A v1.0 JSON-RPC 2.0 (`SendMessage` / `GetTask`), A2A v0.3 JSON-RPC 2.0 (`message/send` / `tasks/get`), and A2A v1.0 HTTP+JSON REST.
- Conditional A2A workflow handling: Direct `Message` (no polling), Blocking `Task` (`COMPLETED` in `SendMessage`), and Async `Task` (`WORKING` / `SUBMITTED` polling via `GetTask`).
- Task state normalization for both v0.3 and v1.0 (`TASK_STATE_*`) states, including `Interrupted` handling for `INPUT_REQUIRED` and `AUTH_REQUIRED`.
- Agent Card caching with `Per Virtual User (Thread)`, `Global (All Users)`, and `Disabled` scopes, plus `supportedInterfaces` discovery and remote proxy localhost protection.
- Full **View Results Tree** request/response trace and per-step HTTP Sub-Results (`AC`, `SM`, `TT - GetTask Poll #N`).
- `A2AWorkflowListener` displaying full stage names, `Polls`, `Task State`, `Total Workflow (ms)`, `Outcome`, and `N/A` for skipped stages.
- JUnit 5 test suite (`A2AResponseParserTest`).

### Fixed
- Deferred `addSubResult()` attachment until after `sampleEnd()` to prevent `ERROR o.a.j.s.SampleResult: sampleEnd called twice` in JMeter 5.6.3.
