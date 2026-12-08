# JMeter A2A Protocol Plugin

[[https://img.shields.io/badge/Version-1.0.0-blue?style=flat-square]](CHANGELOG.md)
[[https://img.shields.io/badge/Apache%20JMeter-5.6.3%2B-orange?style=flat-square]](https://jmeter.apache.org/)
[[https://img.shields.io/badge/Java-17%2B-red?style=flat-square]](https://adoptium.net/)
[[https://img.shields.io/badge/A2A%20Protocol-v1.0%20%7C%20v0.3-purple?style=flat-square]](https://a2a-protocol.org/)
[[https://img.shields.io/badge/License-Apache%202.0-green?style=flat-square]](LICENSE)

An Apache JMeter plugin built with Maven for functional, load, and performance testing of **Generative AI, LLM, and Agentic AI** systems using the **Agent2Agent (A2A)** protocol.

## Features

- **Multi-Version A2A Protocol Support:**
  - `A2A v1.0 JSON-RPC 2.0 (SendMessage, GetTask)` with `A2A-Version: 1.0` header and `ROLE_USER`
  - `A2A v0.3 JSON-RPC 2.0 (message/send, tasks/get)`
  - `A2A v1.0 HTTP+JSON REST (/v1/message:send, /v1/tasks/{id})`
- **Adaptive A2A Workflow:**
  - **Agent Card Discovery (AC):** Fetches `/.well-known/agent-card.json` (or custom path) with `Per Virtual User (Thread)`, `Global (All Users)`, or `Disabled` caching.
  - **Send Message (SM):** Sends the prompt and inspects whether the agent returns a direct `Message` or a `Task`.
  - **Conditional Task Extract (TA) & Task Polling (TT):** Skips polling (`N/A`) for direct `Message` responses and already-terminal `Task` responses; polls `GetTask` only for `WORKING` or `SUBMITTED` tasks.
  - **Workflow Result (WF):** Reports `Success`, `Failure`, or `Interrupted` (`INPUT_REQUIRED` / `AUTH_REQUIRED`), and maps total workflow time directly to JMeter's sample load time.
- **View Results Tree Integration:** Populates full request/response payloads and attaches individual HTTP Sub-Results (`AC - Agent Card Discovery`, `SM - SendMessage`, `TT - GetTask Poll #N`).
- **A2A Workflow Listener:** Displays per-stage timings (`Agent Card`, `Send Message`, `Task Extract`, `Task Polling`, `Total Workflow`), `Polls`, `Task State`, and `Outcome` with `N/A` for skipped stages.

## Screenshots

### A2A Protocol Sampler
[sample/Code_Generated_Image.png]

### A2A Workflow Listener
[sample/Code_Generated_Image2.png]

## Sample Test Plan & Mock Agent

Run any sample agent from the official [a2aproject/a2a-samples](https://github.com/a2aproject/a2a-samples) repository, then open [`sample/sampledesign.jmx`](sample/sampledesign.jmx) in Apache JMeter to try a pre-configured Thread Group with the **A2A Protocol Sampler** and **A2A Workflow Listener**.

## Project Structure

- `pom.xml` — Maven build definition (Java 17, JMeter 5.6.3)
- `src/main/java/com/a2a/jmeter/model/` — Protocol profiles, task state normalization, and JSON-RPC/REST response parser
- `src/main/java/com/a2a/jmeter/sampler/` — `A2ASampler`, `A2ASamplerGui`, and `A2ASampleResult`
- `src/main/java/com/a2a/jmeter/listener/` — `A2AWorkflowListener`
- `src/test/java/com/a2a/jmeter/model/` — JUnit 5 unit tests

## Build & Installation

```bash
mvn clean package
cp target/jmeter-a2a-plugin-1.0.0.jar $JMETER_HOME/lib/ext/
