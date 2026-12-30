# JMeter A2A Protocol Plugin

[![Version](https://img.shields.io/badge/version-1.1.1-blue.svg)](CHANGELOG.md)
[![JMeter](https://img.shields.io/badge/Apache%20JMeter-5.6.3-orange.svg)](https://jmeter.apache.org/)
[![Java](https://img.shields.io/badge/Java-17%2B-red.svg)](https://adoptium.net/)
[![License](https://img.shields.io/badge/License-Apache%202.0-green.svg)](LICENSE)

An Apache JMeter plugin built with Maven for functional, load, and performance testing of **Generative AI, LLM, and Agentic AI** systems using the **Agent2Agent (A2A)** protocol.

### A2A Protocol Sampler

![A2A Protocol Sampler GUI](sample/Code_Generated_Image.png)

### A2A Workflow Listener

![A2A Workflow Listener GUI](sample/Code_Generated_Image2.png)

## Sample Test Plan & Results

Run any sample agent from the official [a2aproject/a2a-samples](https://github.com/a2aproject/a2a-samples) repository, then open [`sample/sampledesign.jmx`](sample/sampledesign.jmx) in Apache JMeter to try a pre-configured Thread Group covering SSE streaming, multi-turn `contextId` correlation, custom headers, and `GetTask` polling, with sample outputs in [`sample/sample-results.jtl`](sample/sample-results.jtl) and [`sample/sample-stage-metrics.csv`](sample/sample-stage-metrics.csv).

### Sample Test Results (A2A Workflow Listener)

| # | Thread / User | Loop | Sampler | Protocol | Response Type | Agent Card (ms) | Send Message (ms) | TTFT (ms) | Task Extract (ms) | Task Polling (ms) | Polls | Task State | Total Workflow (ms) | Outcome |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | Thread Group 1-1 | 1 | A2A Protocol Sampler | JSON_RPC_V1_0 | Blocking Task | 3190 ms | 137 ms | N/A | 0 ms | N/A | N/A | COMPLETED | 3328 ms | Success |
| 2 | Thread Group 1-2 | 1 | A2A Protocol Sampler | JSON_RPC_V1_0 | Async Task | 3275 ms | 176 ms | N/A | 0 ms | 1905 ms | 3 | COMPLETED | 5358 ms | Success |
| 3 | Thread Group 1-3 | 1 | A2A Protocol Sampler | JSON_RPC_V1_0 | SSE Stream | 0 ms (Cached) | 842 ms | 95 ms | N/A | N/A | N/A | COMPLETED | 842 ms | Success |

### Features

- **Supports multiple A2A protocol versions**
  - A2A v1.0 JSON-RPC 2.0 (`SendMessage`, `SendStreamingMessage`, `GetTask`) using the `A2A-Version: 1.0` header and `ROLE_USER`
  - A2A v0.3 JSON-RPC 2.0 (`message/send`, `message/stream`, `tasks/get`)
  - A2A v1.0 REST (`/v1/message:send`, `/v1/message:stream`, `/v1/tasks/{id}`)

- **Handles the full A2A flow automatically**
  - Fetches the agent card from `/.well-known/agent-card.json` (or a custom path) with `supportedInterfaces` binding matching, `capabilities.streaming` detection, and optional caching per virtual user, globally across all users, or turned off.
  - Automatically streams via `SendStreamingMessage` (SSE + **TTFT** and Stream End timings) when the Agent Card advertises `capabilities.streaming: true`, or sends `SendMessage` (handling direct `Message`, `Blocking Task`, and `Async Task` polling automatically—plus automatic fallback to `GetTask` polling when `Non-blocking` is checked or an SSE stream returns a non-terminal `WORKING` task).
  - Exports `A2A_CONTEXT_ID`, `A2A_TASK_ID`, `A2A_TASK_STATE`, `A2A_RESPONSE_TEXT`, and stage timings to JMeter variables for multi-turn correlation (`Context ID` / `Task ID` under the **Advanced** tab).
  - Marks each run as `Success`, `Failure`, or `Interrupted` (`INPUT_REQUIRED` / `AUTH_REQUIRED`) and records the total workflow time as JMeter's sample load time.

- **Custom Auth & Request Headers**
  - Supports Bearer tokens (Basic tab) as well as custom headers (`X-API-Key`, tenant headers, or custom `Authorization` schemes) under the sampler's **Advanced** tab.

- **Works with View Results Tree & Headless CI/CD**
  Logs the full request and response payloads and attaches each HTTP/SSE call as a sub-result (`AC - Agent Card Discovery`, `SM - SendMessage`, `SM - SendStreamingMessage (SSE)`, `TT - GetTask Poll #N`). In headless `jmeter -n` runs, export stage CSV metrics via the listener's Stage Metrics CSV path or `-Ja2a.metrics.csv=stages.csv`.

- **Built-in A2A Workflow Listener**
  Shows per-stage timings (`Agent Card`, `Send Message`, `TTFT`, `Task Extract`, `Task Polling`, `Total Workflow`), poll count, task state, and final outcome, with `N/A` shown for any skipped stage, `.jtl` reload stage reconstruction (collapsing `AC`/`SM`/`TT` sub-results back into their parent row), and CSV export support.

Reference: https://codelabs.developers.google.com/intro-a2a-purchasing-concierge
![A2A Protocol Workflow Diagram](sample/A2A_flow.png)


## Project Structure

- `pom.xml` — Maven build definition (Java 17, JMeter 5.6.3)
- `src/main/java/com/a2a/jmeter/model/` — Protocol profiles, task state normalization, and JSON-RPC/REST/SSE response parser
- `src/main/java/com/a2a/jmeter/sampler/` — `A2ASampler`, `A2ASamplerGui`, and `A2ASampleResult`
- `src/main/java/com/a2a/jmeter/listener/` — `A2AWorkflowListener`, `A2AWorkflowCollector`, and `A2ACsvExporter`
- `src/test/java/com/a2a/jmeter/` — JUnit 5 unit tests (`model`, `sampler`, and `listener`)

## Build & Installation

```bash
mvn clean package
cp target/jmeter-a2a-plugin-1.1.1.jar $JMETER_HOME/lib/ext/
```
