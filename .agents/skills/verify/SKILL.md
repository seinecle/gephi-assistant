---
name: verify
description: End-to-end self-verification of Gephi Assistant (plugin build, server build, generated files checks, release tests, and live simulated HTTP routing walkthrough with edge cases).
---

# Verify Gephi Assistant End-to-End

Run this procedure from the repository root using standard shell tools (`bash`, `java`, `mvn`, `python3`, `curl`). Do not assume any agent-specific tool. Use **only dummy/synthetic data** and the local `--fake` provider (zero paid API calls, zero secrets).

## 1. Environment check (JDK 17)

Select a JDK 17 runtime (required by the Gephi 0.11.x plugin build):

```bash
if [ -z "${JAVA_HOME:-}" ] || ! "$JAVA_HOME/bin/java" -version 2>&1 | grep -q '"17\.'; then
  for cand in /usr/lib/jvm/temurin-17-jdk-amd64 /usr/lib/jvm/java-17-openjdk-amd64 /usr/lib/jvm/openjdk-17; do
    if [ -x "$cand/bin/java" ]; then
      export JAVA_HOME="$cand"
      break
    fi
  done
fi
export PATH="$JAVA_HOME/bin:$PATH"
java -version
```

Verify that `java -version` reports `17.x`.

## 2. Build, automated suites, and generated-file consistency

Run all five checks with bounded timeouts and stop on the first failure:

```bash
timeout 420 mvn -B -ntp verify --file pom.xml
timeout 300 mvn -B -ntp verify --file server/pom.xml
timeout 60 python3 scripts/generate-localizations.py --check
timeout 60 python3 scripts/generate-workflow-docs.py --check
timeout 60 python3 -B -m unittest discover -s scripts/release
```

Confirm both deliverables were produced and are non-empty:

```bash
NBM=$(ls -1 modules/GephiAssistant/target/nbm/gephi-assistant-*.nbm | head -1)
JAR=$(ls -1 server/target/routing-server-*.jar | grep -v 'original-' | head -1)
test -s "$NBM" && test -s "$JAR"
echo "Artifacts OK: $NBM | $JAR"
```

## 3. Live end-to-end walkthrough of the routing server (`--fake`)

Start the built routing server on a loopback test port (`7420`, override with `VERIFY_PORT`) with a disposable runtime directory under `${TMPDIR:-/tmp}`, exercise the main user journey and critical edge cases, then tear down cleanly:

```bash
set -euo pipefail
PORT="${VERIFY_PORT:-7420}"
JAR=$(ls -1 server/target/routing-server-*.jar | grep -v 'original-' | head -1)
WORKDIR=$(mktemp -d "${TMPDIR:-/tmp}/gephi-verify.XXXXXX")
PID=""
cleanup() {
  if [ -n "$PID" ] && kill -0 "$PID" 2>/dev/null; then
    kill "$PID" 2>/dev/null || true
    wait "$PID" 2>/dev/null || true
  fi
  rm -rf "$WORKDIR"
}
trap cleanup EXIT

mkdir -p "$WORKDIR/runtime"
cat > "$WORKDIR/routing.properties" <<CFG
port=$PORT
runtime.directory=$WORKDIR/runtime
proxy.trust.loopback=true
billing.policy=disabled
CFG

java -Drouting.config="$WORKDIR/routing.properties" -jar "$JAR" --fake > "$WORKDIR/server.log" 2>&1 &
PID=$!

# Wait up to 15s for /health
for _ in $(seq 1 30); do
  if curl -sS --max-time 2 "http://127.0.0.1:$PORT/health" >/dev/null 2>&1; then
    break
  fi
  sleep 0.5
done

# Run main user journey and edge-case assertions using synthetic requests only
python3 - "$PORT" <<'PY'
import json, sys, time, urllib.error, urllib.request

port = sys.argv[1]
base = f"http://127.0.0.1:{port}"

def call(method, path, body=None, ip="198.51.100.1", raw=None):
    data = raw if raw is not None else (json.dumps(body).encode("utf-8") if body is not None else None)
    headers = {"X-Real-IP": ip}
    if data is not None:
        headers["Content-Type"] = "application/json"
    req = urllib.request.Request(base + path, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=5) as r:
            return r.status, json.loads(r.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read().decode("utf-8"))

def intent_req(req_id, locale, text, step="start", context=None):
    return {
        "requestId": req_id,
        "workflowVersion": "firststeps-1",
        "stepId": step,
        "locale": locale,
        "text": text,
        "context": {} if context is None else context,
    }

# 1. Health endpoint
code, body = call("GET", "/health")
assert code == 200 and body.get("status") == "ok", f"Health failed: {code} {body}"

# 2. Main user journey (EN open, FR create, EN explore)
code, body = call("POST", "/v1/intent", intent_req("verify-open-000001", "en", "I have a file to open"), ip="198.51.100.10")
assert code == 200 and body["status"] == "OK" and body["intent"] == "open", f"EN open failed: {code} {body}"

code, body = call("POST", "/v1/intent", intent_req("verify-create-0001", "fr", "Je veux créer un réseau"), ip="198.51.100.11")
assert code == 200 and body["status"] == "OK" and body["intent"] == "create", f"FR create failed: {code} {body}"

code, body = call("POST", "/v1/intent", intent_req("verify-explore-001", "en", "My network is already open"), ip="198.51.100.12")
assert code == 200 and body["status"] == "OK" and body["intent"] == "explore", f"EN explore failed: {code} {body}"

# 3. Edge case: idempotent replay vs requestId conflict (409)
code, body = call("POST", "/v1/intent", intent_req("verify-open-000001", "en", "I have a file to open"), ip="198.51.100.13")
assert code == 200 and body["status"] == "OK" and body["intent"] == "open", f"Replay failed: {code} {body}"

code, body = call("POST", "/v1/intent", intent_req("verify-open-000001", "en", "Different text same id"), ip="198.51.100.14")
assert code == 409 and body["status"] == "ID_CONFLICT", f"Conflict check failed: {code} {body}"

# 4. Edge case: privacy boundary (non-empty context must be rejected with 400)
code, body = call("POST", "/v1/intent", intent_req("verify-ctx-0000001", "en", "open file", context={"graph": "forbidden"}), ip="198.51.100.15")
assert code == 400 and body["status"] == "INVALID_CONTEXT", f"Context boundary failed: {code} {body}"

# 5. Edge case: 100-word limit (>100 words rejected with 400)
over_limit = " ".join(["word"] * 101)
code, body = call("POST", "/v1/intent", intent_req("verify-words-00001", "en", over_limit), ip="198.51.100.16")
assert code == 400, f"Over-limit word count not rejected: {code} {body}"

# 6. Edge case: unsupported locale, wrong method, malformed JSON
code, body = call("POST", "/v1/intent", intent_req("verify-locale-0001", "es", "open file"), ip="198.51.100.17")
assert code == 400 and body["status"] == "UNSUPPORTED_LOCALE", f"Locale check failed: {code} {body}"

code, body = call("GET", "/v1/intent", ip="198.51.100.18")
assert code == 405 and body["status"] == "METHOD_NOT_ALLOWED", f"Method check failed: {code} {body}"

code, body = call("POST", "/v1/intent", raw=b"{bad json", ip="198.51.100.19")
assert code == 400, f"Malformed JSON not rejected: {code} {body}"

# Pause briefly so global rate bucket (burst=10, 1/s) refills cleanly
time.sleep(2.2)

# 7. Edge case: ambiguous and negated inputs
code, body = call("POST", "/v1/intent", intent_req("verify-ambig-00001", "en", "open or create"), ip="198.51.100.20")
assert code == 200 and body["status"] == "AMBIGUOUS", f"Ambiguous check failed: {code} {body}"

code, body = call("POST", "/v1/intent", intent_req("verify-neg-0000001", "en", "do not open a file"), ip="198.51.100.21")
assert code == 200 and body["status"] == "OK" and body["intent"] == "NONE", f"Negation check failed: {code} {body}"

# Refill global tokens before testing daily budget cap and per-IP burst=3 limit
time.sleep(5.2)

# 8. Edge case: daily budget cap (FakeProvider reserves 0.20 USD/call -> 5 calls hit $1 cap, 6th returns 429 DAILY_BUDGET_EXHAUSTED)
code, body = call("POST", "/v1/intent", intent_req("verify-budget-0001", "en", "I have a file"), ip="198.51.100.22")
assert code == 429 and body["status"] == "DAILY_BUDGET_EXHAUSTED" and body.get("resetAt"), f"Budget cap check failed: {code} {body}"

# 9. Edge case: per-IP burst rate limit (3 rapid cached replays succeed, 4th immediate call returns 429 RATE_LIMITED)
for i in range(3):
    code, body = call("POST", "/v1/intent", intent_req("verify-open-000001", "en", "I have a file to open"), ip="198.51.100.99")
    assert code == 200 and body["status"] == "OK", f"Rate burst #{i+1} unexpectedly failed: {code} {body}"
code, body = call("POST", "/v1/intent", intent_req("verify-open-000001", "en", "I have a file to open"), ip="198.51.100.99")
assert code == 429 and body["status"] == "RATE_LIMITED", f"Rate limit not enforced: {code} {body}"

print("PASS: all 15 live routing-server journey and edge-case assertions succeeded.")
PY
```

## 4. Recognizing a correct result

Verification **PASSES** only when every one of the following holds:
- `mvn verify --file pom.xml` and `mvn verify --file server/pom.xml` exit `0` with zero test failures/errors.
- Both Python `--check` scripts and `unittest discover -s scripts/release` exit `0`.
- Both artifacts (`gephi-assistant-*.nbm` and `routing-server-*.jar`) exist and are non-empty.
- The live `--fake` server prints `PASS: all 15 live routing-server journey and edge-case assertions succeeded.` and exits `0`.
- The temporary server process is stopped and its temporary directory is removed.

If any step fails, report the exact failing command and assertion; do not claim success.

## 5. What this skill does NOT cover
- Launching a real Gephi Desktop GUI under Xvfb (`scripts/run-desktop-qa.sh`, `scripts/run-i18n-qa.sh`, `scripts/run-install-qa.sh`), which requires Gephi Desktop binaries, Xvfb, and CJK fonts.
- Live paid TypeSafe JEV provider accuracy, billing behavior, or network latency (`scripts/run-paid-smoke.py`).
- Interactive plugin installation/upgrade inside Gephi on Windows or macOS, assistive technology, or real user testing.
