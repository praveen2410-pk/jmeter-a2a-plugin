# Contributing to JMeter A2A Protocol Plugin

Contributions from human developers, AI coding agents, and automation bots are welcome.

## AI Agent & Bot Commit Attribution (`Co-authored-by`)

When an AI coding agent or automation bot assists with code, tests, documentation, or sample updates, include a `Co-authored-by` trailer at the bottom of the commit message (separated from the body by a blank line):

```text
Describe your change briefly

Co-authored-by: Antigravity (Google Gemini) <noreply@google.com>
```

### Standard Trailers

- **AI Coding Agent (Antigravity / Google Gemini):**
  `Co-authored-by: Antigravity (Google Gemini) <noreply@google.com>`
- **GitHub Actions Bot** (for workflow-generated commits):
  `Co-authored-by: github-actions[bot] <41898282+github-actions[bot]@users.noreply.github.com>`
- **Dependabot** (for dependency update commits):
  `Co-authored-by: dependabot[bot] <49699333+dependabot[bot]@users.noreply.github.com>`

### Enable the Repository Commit Template

Configure Git locally to pre-populate the trailer options in your commit editor:

```bash
git config commit.template .gitmessage
```

> **Note:** GitHub displays `Co-authored-by` entries on commit pages and in Git history. GitHub's repository sidebar **Contributors** count excludes `[bot]` accounts and emails not linked to a GitHub user account, so bot/agent attribution appears primarily in commit history, pull requests, and `README.md` / `CONTRIBUTING.md`.
