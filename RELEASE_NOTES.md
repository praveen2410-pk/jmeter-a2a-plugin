# Release Notes — JMeter A2A Protocol Plugin v1.0.2

**Release Date:** 2026-12-09  
**Compatibility:** Apache JMeter 5.6.3+ | Java 17+

## What's New in v1.0.2

- **SSE Streaming & TTFT (`SendStreamingMessage`):** Stream A2A responses over Server-Sent Events (`SendStreamingMessage`, `message/stream`, `/v1/message:stream`) and track **TTFT (Time To First Token/Event)** in `A2A Workflow Listener` and JMeter latency.
- **Multi-Turn Conversations:** Extract `contextId`, `taskId`, `taskState`, and reply text into JMeter variables (`A2A_CONTEXT_ID`, `A2A_TASK_ID`, `A2A_TASK_STATE`, `A2A_RESPONSE_TEXT`) and pass `Context ID` / `Task ID` on follow-up samplers to chain turns or resume `INPUT_REQUIRED` tasks.
- **Custom Headers & `A2A Agent Defaults`:** Add custom auth/tenant headers (`X-API-Key`, custom `Authorization`, etc.) and share Base URL, Protocol, Cache Scope, Polling Timeouts, Bearer Token, and Headers via the new **A2A Agent Defaults** config element.
- **Non-GUI (`jmeter -n`) CSV Export:** Export full A2A stage metrics to CSV in headless CI/CD runs using the listener's Stage Metrics CSV field or `-Ja2a.metrics.csv=stages.csv`.
- **Protocol & Repo Cleanup:** Added `supportedInterfaces` binding matching, bounded listener table memory (`5000` rows), removed duplicate source directory, and cleaned `sample/sampledesign.jmx`.

## Installation

1. Build the plugin JAR:
   ```bash
   mvn clean package
   ```
2. Copy `target/jmeter-a2a-plugin-1.0.2.jar` into `$JMETER_HOME/lib/ext/` (remove any earlier `1.0.0` / `1.0.1` JARs).
3. Restart JMeter.
