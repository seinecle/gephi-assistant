# Declaring a major assistant release

A **major release** is a deliberate editorial choice. Any new three-part version can qualify, including 0.2.2. A merge, a normal tag or a change to the first number alone never publishes an assistant.

## Before the tag

1. Work on `main` in [the public repository](https://github.com/seinecle/gephi-assistant). Keep the module identity and increment the module version in `modules/GephiAssistant/pom.xml` and `src/main/nbm/manifest.mf` in that module. Keep `codeNameBase` unchanged. The server version is independent.
2. Write `releases/X.Y.Z.json` using [0.2.2](../releases/0.2.2.json) as an example. Describe one task the reader can try and what changed. Use one plain paragraph per language, 1–480 characters. English and French are required. The site also supports de, it, es, zh and ar and uses English when a translation is missing.
3. Run the [build checks](../README.md#build-and-contribute) and [desktop checks](review.md). Preview the release in `target/assistant-release/assistant-major-vX.Y.Z/`. This folder is local and is excluded from Git.
4. Push the reviewed commit to `main`. Wait for the ordinary **build** workflow to pass. Confirm the public router remains compatible if the workflow protocol changed.

```sh
version=0.2.2  # use the next unused version for the next release
python3 scripts/release/prepare.py "assistant-major-v$version"
git push origin main
```

## Publish once

From the exact tested commit, after declaring it major, run these two commands. Never move an existing release tag.

```sh
git tag -a "assistant-major-v$version" -m "Gephi Assistant $version"
git push origin "refs/tags/assistant-major-v$version"
```

[The release workflow](../.github/workflows/assistant-major.yml) checks the tag’s commit belongs to `main`, runs Gephi validation and tests, then checks the tag, POM, NBM, embedded module, panel and notes. Only a separate job with release permission publishes the NBM, `SHA256SUMS` and `assistant.json` to [GitHub Releases](https://github.com/seinecle/gephi-assistant/releases). The checked release is marked Latest in the dedicated repository. No deployment key, service configuration, server archive or QA profile is required.

The [Nocode Functions page](https://nocodefunctions.com/gephi-plugins/) checks public releases through a server-side timer every 15 minutes. It uses the highest valid non-draft, non-prerelease assistant version. Verify the page in French and English and download from its button. The public page remains marked experimental until the plugin is listed by Gephi. A release here does not submit to the Gephi store or deploy the optional routing server.

## Test an upgrade

On Linux with JDK 17, Maven, Python 3, curl, and Xvfb, run the following from the project root. Supply the actual release file to repeat the checks after publication.

```sh
bash scripts/run-install-qa.sh "$(python3 scripts/artifacts.py nbm)"
```

The script verifies the SHA-256 of the historical 0.2.1 NBM before loading it. Set `QA_BASELINE_NBM` to an existing copy for offline use and `QA_GEPHI=0.11.1` to test the minimum host version. The default is 0.11.4. The NetBeans installer uses disposable user directories. A fresh installation and an upgrade both need to open a single **Gephi Assistant** after restart. An upgrade must retain the offline setting. The major workflow runs this check on the staged NBM before the publication job receives write permission.

## Check a download

Download `SHA256SUMS` from the same GitHub release. Compare the digest with the downloaded file. The checksum detects corruption. It relies on the same publisher as the download.

```sh
sha256sum --check SHA256SUMS
# macOS
shasum -a 256 -c SHA256SUMS
# Windows PowerShell
Get-FileHash .\gephi-assistant-0.2.2.nbm -Algorithm SHA256
```

## Recovery and trust

- A failed build never enters the write job. Check GitHub Actions for the failed step. Retry a transient failure on the same commit only after checking whether a release or draft already exists. Fix source errors under a fresh version.
- To withdraw a broken release, take it out of the public releases list. Confirm the page returns to the preceding version after synchronization. If the new repository has no qualifying release, the operator can fall back to the verified 0.2.1 release in the previous repository. For an API outage the last verified record stays in place. The Nocode Functions operator guide is in `scripts/gephi-plugins/README.md` in that project.
- Treat permission to push assistant tags as publication access. Restrict creation, modification and deletion of `assistant-major-v*` through a repository tag ruleset. A branch ancestry check inside a tagged workflow alone cannot protect the workflow from a writer who can replace it.
