# Release Notes — JMeter A2A Protocol Plugin v1.0.0

**Release Date:** 2026-12-08  
**Compatibility:** Apache JMeter 5.6.3+ | Java 17+

## Highlights

- **First Production Release (`1.0.0`):** Complete JMeter Sampler and Workflow Listener purpose-built for the Agent-to-Agent (A2A) protocol.
- **No Forced `GetTask` Calls:** Automatically distinguishes direct `Message` responses from `Task` responses and polls only when a task is non-terminal (`WORKING` or `SUBMITTED`).
- **A2A v1.0 & v0.3 Ready:** Switch protocol bindings from the sampler dropdown without editing scripts.
- **Clean JMeter Diagnostics:** Full request/response inspection in **View Results Tree** and clear `N/A` stage reporting in **A2A Workflow Listener**.

## Installation

1. Build the plugin JAR:
   ```bash
   mvn clean package
   ```
2. Copy `target/jmeter-a2a-plugin-1.0.0.jar` into `$JMETER_HOME/lib/ext/` (remove any earlier snapshot/dev JARs).
3. Restart JMeter.
