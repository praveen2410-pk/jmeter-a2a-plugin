# Release Notes — JMeter A2A Protocol Plugin v1.1.0

**Release Date:** 2026-12-09  
**Compatibility:** Apache JMeter 5.6.3+ | Java 17+

## What's New in v1.1.0

- **JTL Save & Reload Support in `A2A Workflow Listener`:** Reloading a `.jtl` CSV file no longer splits each A2A sub-step (`AC - ...`, `SM - ...`, `TT - GetTask Poll #N`) into separate `N/A` rows—sub-results merge cleanly back into a single row per sampler with restored `Agent Card (ms)`, `Send Message (ms)`, `TTFT (ms)`, `Polls`, `Task Polling (ms)`, `Response Type`, `Task State`, and `Outcome`.
- **Automatic Streaming + Sync/Poll Detection:** Automatically runs `SendStreamingMessage` (SSE) when the Agent Card declares `capabilities.streaming: true`, or `SendMessage` + `GetTask` polling (also supporting `Non-blocking` polling override and non-terminal SSE-to-polling fallback).
- **Clean 2-Tab GUI & Adjustable Prompt Box:** Organized into **Basic** and **Advanced** tabs with a medium scrollable Prompt box (`-` / `+` height controls) and inline `Custom Headers` (removed separate `A2A Agent Defaults` config element).
- **Reliability & Edge-Case Fixes:** Guaranteed `A2AWorkflowCollector` creation for CSV export, fast failure when non-terminal tasks omit `id`, terminal `lastChunk: true` SSE frame detection, stale `A2A_TASK_ID` cleanup, and safe JSON `null` parsing.
- **Updated Sample Test Plan & Results:** Added runnable sample `.jmx`, `.jtl`, and stage `.csv` files under `sample/`.

## Installation

1. Build the plugin JAR:
   ```bash
   mvn clean package
   ```
2. Copy `target/jmeter-a2a-plugin-1.1.0.jar` into `$JMETER_HOME/lib/ext/` (remove any earlier `1.0.x` JARs).
3. Restart JMeter.
