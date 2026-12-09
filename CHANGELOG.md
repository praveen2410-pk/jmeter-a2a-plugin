# Changelog

All notable changes to this project will be documented in this file.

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
