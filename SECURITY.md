# Security Policy

## Supported Versions

Only the latest minor release line receives security and bug-fix updates.

| Version | Supported |
| ------- | --------- |
| `1.1.x` | Yes |
| `1.0.x` | Security fixes only (upgrade to `1.1.x` recommended) |
| `< 1.0` | No |

## Dependency Notes

`jackson-databind` is declared with `<scope>provided</scope>` and pinned to match the version bundled by Apache JMeter `5.6.3` (`2.16.1`). At runtime, Apache JMeter owns the Jackson version on its classpath; this plugin does not shade or redistribute Jackson.

## Reporting a Vulnerability

Please report suspected vulnerabilities privately rather than opening a public issue:

1. Use **GitHub Security Advisories** (**Security → Report a vulnerability**) on this repository: https://github.com/praveen2410-pk/jmeter-a2a-plugin/security/advisories/new
2. Include the plugin version, Apache JMeter version, Java version, reproduction steps, and impact assessment.

You can expect an initial acknowledgment within **5 business days**, and fixes for confirmed issues will be released in a patched `v1.x.y` release with a GitHub release note.
