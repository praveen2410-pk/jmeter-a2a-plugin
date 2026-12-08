# JMeter A2A Protocol Plugin (v1.1.0)

Apache JMeter Sampler and Custom Workflow Listener built with Maven for load-testing **Agent-to-Agent (A2A)** endpoints.

## Key Features

- **Protocol / Version Dropdown:** Supports `A2A JSON-RPC 2.0 (message/send, tasks/get)`, `A2A JSON-RPC 2.0 Legacy (SendMessage, GetTask)`, and `A2A HTTP+JSON REST (/v1/message:send, /v1/tasks/{id})`.
- **View Results Tree Support:** Attaches full request/response data plus individual HTTP Sub-Results (`AC - Agent Card Discovery`, `SM - SendMessage`, `TT - GetTask Poll #N`).
- **Agent Card Cache Scope:** `Per Virtual User (Thread)` (stored in JMeter thread variables), `Global (All Users)`, or `Disabled`.
- **Standard A2A Workflow Listener:** Displays `Protocol`, `Response Type`, `Agent Card (ms)`, `Send Message (ms)`, `Task Extract (ms)`, `Task Polling (ms)`, `Polls`, `Task State`, `Total Workflow (ms)`, and `Outcome` (with `N/A` for skipped stages).
- **Sample Load Time = Total Workflow Time:** `SampleResult.getTime()` measures the full end-to-end A2A workflow (`Agent Card + Send Message + Task Extract + Task Polling`).

## Build & Install

```bash
mvn clean package
cp target/jmeter-a2a-plugin-1.1.0.jar $JMETER_HOME/lib/ext/
```
