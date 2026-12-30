# JMeter A2A Protocol Plugin

[![Version](https://img.shields.io/badge/version-1.1.0-blue.svg)](CHANGELOG.md)
[![JMeter](https://img.shields.io/badge/Apache%20JMeter-5.6.3%2B-orange.svg)](https://jmeter.apache.org/)
[![Java](https://img.shields.io/badge/Java-17%2B-red.svg)](https://adoptium.net/)
[![License](https://img.shields.io/badge/License-Apache%202.0-green.svg)](LICENSE)
[![PerfAtlas](https://img.shields.io/badge/PerfAtlas-View_Plugin-b0d600?logo=apachejmeter&logoColor=white)](https://plugins.jmeter.ai/plugin/jmeter-a2a-plugin/)

An Apache JMeter plugin for functional, load, and performance testing of **Generative AI, LLM, and Agentic AI** systems using the **Agent2Agent (A2A)** protocol (`v1.0` / `v1.0.1` and `v0.3`, JSON-RPC 2.0 and HTTP+JSON REST).

### A2A Protocol Sampler

![A2A Protocol Sampler UI](sample/sampler-ui.png)

### A2A Workflow Listener

![A2A Workflow Listener UI](sample/workflow-listener-ui.png)

## Quick Installation

### Option 1: JMeter Plugins Manager (Recommended)

In Apache JMeter GUI: **Options → Plugins Manager → Available Plugins**, search for **`A2A Protocol Plugin`**, and click **Apply Changes and Restart JMeter**.

Or via CLI:

```bash
# Linux / macOS
PluginsManagerCMD.sh install jmeter-a2a-plugin

# Windows
PluginsManagerCMD.bat install jmeter-a2a-plugin
```

Or in Docker:

```bash
docker run --rm --user "$(id -u):$(id -g)" \
  -e JMETER_PLUGINS=jmeter-a2a-plugin \
  -v "$PWD:/jmeter" \
  qainsights/jmeter:5.6.3 -n -t test.jmx -l results.jtl
```

### Option 2: Download Pre-built JAR

Download the latest JAR from [GitHub Releases](https://github.com/praveen2410-pk/jmeter-a2a-plugin/releases/latest), copy it into `$JMETER_HOME/lib/ext/`, and restart JMeter.

### Option 3: Build from Source

```bash
mvn -B clean test package
cp target/jmeter-a2a-plugin-1.1.0.jar "$JMETER_HOME/lib/ext/"
```

## Quick Start

1. Start any A2A-compatible agent (for example from [a2aproject/a2a-samples](https://github.com/a2aproject/a2a-samples)) on `http://127.0.0.1:8080`.
2. Open [`sample/sampledesign.jmx`](sample/sampledesign.jmx) in Apache JMeter.
3. Run the Thread Group — it exercises SSE streaming (with TTFT), multi-turn `contextId` correlation, custom headers, and async `GetTask` polling.
4. For headless CI/CD runs with stage CSV export:

```bash
jmeter -n -t sample/sampledesign.jmx -l results.jtl -Ja2a.metrics.csv=stage-metrics.csv
```

Sample outputs are included in [`sample/sample-results.jtl`](sample/sample-results.jtl) and [`sample/sample-stage-metrics.csv`](sample/sample-stage-metrics.csv).

### Sample Test Results (A2A Workflow Listener)

| # | Thread / User | Loop | Sampler | Protocol | Response Type | Agent Card (ms) | Send Message (ms) | TTFT (ms) | Task Extract (ms) | Task Polling (ms) | Polls | Task State | Total Workflow (ms) | Outcome |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | Thread Group 1-1 | 1 | A2A Protocol Sampler | JSON_RPC_V1_0 | Blocking Task | 3190 ms | 137 ms | N/A | 0 ms | N/A | N/A | COMPLETED | 3328 ms | Success |
| 2 | Thread Group 1-2 | 1 | A2A Protocol Sampler | JSON_RPC_V1_0 | Async Task | 3275 ms | 176 ms | N/A | 0 ms | 1905 ms | 3 | COMPLETED | 5358 ms | Success |
| 3 | Thread Group 1-3 | 1 | A2A Protocol Sampler | JSON_RPC_V1_0 | SSE Stream | 0 ms (Cached) | 842 ms | 95 ms | N/A | N/A | N/A | COMPLETED | 842 ms | Success |

## Features

- **Multiple A2A protocol versions & bindings**
  - A2A v1.0 JSON-RPC 2.0 (`SendMessage`, `SendStreamingMessage`, `GetTask`) with `A2A-Version: 1.0` and `ROLE_USER`
  - A2A v0.3 JSON-RPC 2.0 (`message/send`, `message/stream`, `tasks/get`)
  - A2A v1.0 HTTP+JSON REST (`/v1/message:send`, `/v1/message:stream`, `/v1/tasks/{id}`, avoiding duplicate `/v1/v1` when the Agent Card interface URL already ends with `/v1`, and sending `Content-Type: application/a2a+json`)

- **Automatic end-to-end A2A workflow handling**
  - Fetches the Agent Card from `/.well-known/agent-card.json` (or a custom path) with `supportedInterfaces` binding matching, `capabilities.streaming` detection, and optional caching (`Per Virtual User`, `Global`, or `Disabled`). Corrupt/non-JSON responses are not cached.
  - Automatically streams via `SendStreamingMessage` (SSE + **TTFT** and Stream End timings) when the Agent Card advertises `capabilities.streaming: true`, or sends `SendMessage` (handling direct `Message`, `Blocking Task`, and `Async Task` polling automatically—plus automatic fallback to `GetTask` polling when `Non-blocking` is checked or an SSE stream returns a non-terminal `WORKING` task).
  - Exports `A2A_CONTEXT_ID`, `A2A_TASK_ID`, `A2A_TASK_STATE`, `A2A_RESPONSE_TEXT`, and stage timings to JMeter variables for multi-turn correlation (`Context ID` / `Task ID` under the **Advanced** tab).
  - Marks each run as `Success`, `Failure` (preserving the HTTP status code on HTTP failures), or `Interrupted` (`INPUT_REQUIRED` / `AUTH_REQUIRED`) and records total workflow time as JMeter's sample load time.

- **Custom Auth & Request Headers**
  - Supports Bearer tokens (**Basic** tab) as well as custom headers (`X-API-Key`, tenant headers, custom `Content-Type`, or custom `Authorization` schemes) under the **Advanced** tab.

- **View Results Tree & Headless CI/CD Support**
  - Logs full request/response payloads and attaches each HTTP/SSE step as a sub-result (`AC - Agent Card Discovery`, `SM - SendMessage`, `SM - SendStreamingMessage (SSE)`, `TT - GetTask Poll #N`).
  - Exports stage metrics CSV (including `contextId` and `taskId`) in headless `jmeter -n` runs via the listener's Stage Metrics CSV path or `-Ja2a.metrics.csv=stages.csv`.

- **Built-in A2A Workflow Listener**
  - Displays per-stage timings (`Agent Card`, `Send Message`, `TTFT`, `Task Extract`, `Task Polling`, `Total Workflow`), poll count, task state, and final outcome, with `N/A` for skipped stages, `.jtl` reload stage reconstruction (collapsing `AC`/`SM`/`TT` sub-results back into their parent row), and GUI table CSV export (**Export Table CSV...**).

![A2A Protocol Workflow Diagram](sample/A2A_flow.png)

Reference: https://codelabs.developers.google.com/intro-a2a-purchasing-concierge

## Compatibility & Dependency Notes

- **Apache JMeter:** `5.6.3+` (compiled with Java `--release 17`)
- **Jackson:** `jackson-databind` is `scope=provided` and intentionally aligned with Apache JMeter `5.6.3`'s bundled Jackson `2.16.1` to prevent classpath mismatches.
- **A2A `v1.0.1`:** HTTP+JSON REST requests send `Content-Type: application/a2a+json` (overridable via **Custom Headers**). If your server mounts `/message:send` without a `/v1` prefix, use a JSON-RPC binding or customize via Agent Card `supportedInterfaces`.
- **SSE `artifactUpdate`:** Omitted `append` defaults to `true` for compatibility with chunk-streaming agents; explicit `append: false` replaces the accumulated buffer.

## Project Structure

- `pom.xml` — Maven build definition (Java 17 release, JMeter 5.6.3, Jackson 2.16.1 provided)
- `src/main/java/com/a2a/jmeter/model/` — Protocol profiles, task state normalization, and JSON-RPC/REST/SSE response parser
- `src/main/java/com/a2a/jmeter/sampler/` — `A2ASampler`, `A2ASamplerGui`, and `A2ASampleResult`
- `src/main/java/com/a2a/jmeter/listener/` — `A2AWorkflowListener`, `A2AWorkflowCollector`, and `A2ACsvExporter`
- `src/test/java/com/a2a/jmeter/` — JUnit 5 unit tests (`model`, `sampler`, and `listener`)

## Contributing & Security

- Contributions are welcome! See [`CONTRIBUTING.md`](CONTRIBUTING.md) for setup and PR guidelines.
- Found a security issue? See [`SECURITY.md`](SECURITY.md).
- Licensed under the [Apache License 2.0](LICENSE).
