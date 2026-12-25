# Gephi Assistant — Repository Instructions

Common instructions for coding agents (Codex, Antigravity, Claude Code).

## Project overview
- **Gephi plugin** (`pom.xml`, `modules/GephiAssistant/`): guided Gephi Desktop 0.11.x plugin (`.nbm`), five languages (`en`, `fr`, `de`, `it`, `zh`). Works completely offline.
- **Shared workflow & protocol** (`shared/`): canonical workflow (`workflow.json`), request/response validation (`IntentProtocol`, `TextLimits`), resource catalog.
- **Optional routing server** (`server/pom.xml`, `server/`): loopback HTTP service (`/health`, `/v1/intent`) returning a single suggested workflow choice for user confirmation. Never receives graph data, files, or history (`context` must stay `{}`).

## Build & verification requirements
- Use **JDK 17** and Maven. Set `JAVA_HOME` to a JDK 17 installation if the default `java` is another version.
- Never use real API keys, paid providers, or production credentials during development or verification. Always use simulated providers (`--fake` for the routing server) and synthetic/dummy data.
- Keep private configs, credentials, and runtime ledgers outside Git and never commit them.
- Before claiming a change is ready, run the full end-to-end verification procedure in `.agents/skills/verify/SKILL.md` and report every check run plus any unverified areas.
- Never push directly to `main` or deploy to production; deliver changes on a feature branch or pull request.

## Key files
- Documentation & architecture: `README.md`, `docs/developer.md`, `docs/server.md`, `docs/review.md`.
- Localization & workflow generators: `scripts/generate-localizations.py`, `scripts/generate-workflow-docs.py` (always run with `--check` after edits to `shared/` or `scripts/i18n/`).
