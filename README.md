# JMeter A2A Protocol Plugin

[![Version](https://img.shields.io/badge/version-1.0.1-blue.svg)](CHANGELOG.md)
[![JMeter](https://img.shields.io/badge/Apache%20JMeter-5.6.3-orange.svg)](https://jmeter.apache.org/)
[![Java](https://img.shields.io/badge/Java-17%2B-red.svg)](https://adoptium.net/)
[![License](https://img.shields.io/badge/License-Apache%202.0-green.svg)](LICENSE)

An Apache JMeter plugin built with Maven for functional, load, and performance testing of **Generative AI, LLM, and Agentic AI** systems using the **Agent2Agent (A2A)** protocol.

### Features

- **Supports multiple A2A protocol versions**
  - A2A v1.0 JSON-RPC 2.0 (`SendMessage`, `GetTask`) using the `A2A-Version: 1.0` header and `ROLE_USER`
  - A2A v0.3 JSON-RPC 2.0 (`message/send`, `tasks/get`)
  - A2A v1.0 REST (`/v1/message:send`, `/v1/tasks/{id}`)

- **Handles the full A2A flow automatically**
  - Fetches the agent card from `/.well-known/agent-card.json` (or a custom path) with optional caching per virtual user, globally across all users or turned off.
  - Sends your prompt and checks whether the agent replies directly with a `Message` or starts a `Task`.
  - Polls `GetTask` only when a task is still `WORKING` or `SUBMITTED`, and skips polling (`N/A`) for direct messages or already completed tasks.
  - Marks each run as `Success`, `Failure`, or `Interrupted` (`INPUT_REQUIRED` / `AUTH_REQUIRED`) and records the total workflow time as JMeter's sample load time.

- **Works with View Results Tree**
  Logs the full request and response payloads and attaches each HTTP call as a sub-result (`AC - Agent Card Discovery`, `SM - SendMessage`, `TT - GetTask Poll #N`) so you can inspect every step.

- **Built-in A2A Workflow Listener**
  Shows per-stage timings (`Agent Card`, `Send Message`, `Task Extract`, `Task Polling`, `Total Workflow`), poll count, task state, and final outcome, with `N/A` shown for any skipped stage.

Reference: https://codelabs.developers.google.com/intro-a2a-purchasing-concierge
![Import Options](sample/A2A_flow.png)

### A2A Protocol Sampler

![Import Options](sample/Code_Generated_Image.png)

### A2A Workflow Listener

![Import Options](sample/Code_Generated_Image2.png)

## Sample Test Plan & Mock Agent

Run any sample agent from the official [a2aproject/a2a-samples](https://github.com/a2aproject/a2a-samples) repository, then open [`sample/sampledesign.jmx`](sample/sampledesign.jmx) in Apache JMeter to try a pre-configured Thread Group with the **A2A Protocol Sampler** and **A2A Workflow Listener**.

### Sample Test Results (A2A Workflow Listener)

| # | Thread / User | Loop | Sampler | Protocol | Response Type | Agent Card (ms) | Send Message (ms) | Task Extract (ms) | Task Polling (ms) | Polls | Task State | Total Workflow (ms) | Outcome |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | Thread Group 1-1 | 1 | A2A Protocol Sampler | JSON_RPC_V1_0 | Blocking Task | 3190 ms | 137 ms | 0 ms | N/A | N/A | COMPLETED | 3328 ms | Success |
| 2 | Thread Group 1-2 | 1 | A2A Protocol Sampler | JSON_RPC_V1_0 | Async Task | 3275 ms | 176 ms | 0 ms | 1905 ms | 3 | COMPLETED | 5358 ms | Success |

## Project Structure

- `pom.xml` — Maven build definition (Java 17, JMeter 5.6.3)
- `src/main/java/com/a2a/jmeter/model/` — Protocol profiles, task state normalization, and JSON-RPC/REST response parser
- `src/main/java/com/a2a/jmeter/sampler/` — `A2ASampler`, `A2ASamplerGui`, and `A2ASampleResult`
- `src/main/java/com/a2a/jmeter/listener/` — `A2AWorkflowListener`
- `src/test/java/com/a2a/jmeter/` — JUnit 5 unit tests (`model`, `sampler`, and `listener`)

## Build & Installation

```bash
mvn clean package
cp target/jmeter-a2a-plugin-1.0.1.jar $JMETER_HOME/lib/ext/
```
### Current Limitations

* **Auth:** Only `Authorization: Bearer` tokens are supported (no custom headers like `X-API-Key` or other auth schemes).
* **Responses:** Handles standard `Task` and direct text `Message` responses only; `SendStreamingMessage` (SSE) is not supported yet.

### Planned Improvements

* **Multi-Turn Conversations:** Extract `contextId` and reply text into JMeter variables, plus add a sampler `Context ID` field to chain turns or resume `INPUT_REQUIRED` tasks.
* **SSE Streaming & TTFT:** Support `SendStreamingMessage` over Server-Sent Events with Time To First Token/Event (TTFT) and total stream duration metrics.
* **Non-GUI Metrics Export:** Export workflow stage timings (`Agent Card`, `Send Message`, `Task Polling`, `Polls`, `Task State`, `Loop`) to CSV/JTL during headless `jmeter -n` runs for CI/CD.
* **Custom Headers & Shared Defaults:** Add custom/tenant request headers and an A2A Agent Defaults config element to avoid repeating Base URL and auth settings across samplers.
