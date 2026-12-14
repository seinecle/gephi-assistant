# Gephi Assistant

See the [project README](../../README.md) for installation and all three offline starting journeys.

```sh
mvn -B -ntp -f modules/GephiAssistant/pom.xml clean verify
```

Installable artifact: `target/nbm/gephi-assistant-0.2.2.nbm`. Tested with Gephi 0.11.1 and 0.11.4, Java bytecode release 17.

Native EN/FR/zh/IT/DE localization follows Gephi’s language setting. [Language selection, Italian launcher option and QA](../../docs/i18n.md). [Download](https://nocodefunctions.com/gephi-plugins/) · [First network](../../docs/first-network.md) · [Release process](../../docs/release.md).

The Maven artifact name is `gephi-assistant`. Keep the explicit NetBeans code name and saved settings for upgrades. The beginner panel never invokes AgentEngine or enables MCP.

Matt Artz's original idea/work inspired this development: https://github.com/MattArtzAnthro/gephi-ai
Beginner-guided implementation by Clément Levallois; no endorsement implied.
Pedagogical synthesis: https://seinecle.github.io/gephi-tutorials/
See LICENSE, THIRD_PARTY_NOTICES.md and the bundled NetworkX dataset license.
