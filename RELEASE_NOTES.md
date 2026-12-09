# Release Notes — JMeter A2A Protocol Plugin v1.0.1

**Release Date:** 2026-12-09  
**Compatibility:** Apache JMeter 5.6.3+ | Java 17+

## What's Fixed & Improved

- **Thread & Loop Mapping (#2):** Added `Thread / User` and `Loop` columns to **A2A Workflow Listener** using the virtual user thread name and loop iteration captured by `A2ASampler`.
- **Unit Tests:** Added `A2AWorkflowListenerTest` covering multi-user/loop rows, standard `SampleResult` fallback, and table clearing.

## Installation

1. Build the plugin JAR:
   ```bash
   mvn clean package
   ```
2. Copy `target/jmeter-a2a-plugin-1.0.1.jar` into `$JMETER_HOME/lib/ext/` (remove any earlier `1.0.0` or snapshot JARs).
3. Restart JMeter.
