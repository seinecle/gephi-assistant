#!/usr/bin/env bash
# Real NetBeans install and update operations. Only the two fixture NBMs enter isolated profiles.
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ $# != 1 ]]; then echo "Usage: $0 gephi-assistant-X.Y.Z.nbm" >&2; exit 2; fi
candidate=$(realpath "$1")
mkdir -p target/qa
work=$(mktemp -d "$PWD/target/qa/installer-XXXXXXXX")
old=${QA_BASELINE_NBM:-"$work/text2gephi-0.2.1.nbm"}
if [[ -z ${QA_BASELINE_NBM:-} ]]; then
    curl -fsSL --max-time 60 --retry 2 -o "$old" \
        https://github.com/seinecle/gephi-plugins-word-cloud/releases/download/assistant-major-v0.2.1/text2gephi-0.2.1.nbm
fi
echo "659008aede612619d478c54d1536b115589af83b3bd9caa045647b02566d32d9  $old" | sha256sum --strict --check
jdk=${QA_JDK:-${JAVA_HOME:-/usr/lib/jvm/temurin-17-jdk-amd64}}
source scripts/qa/prepare-runtime.sh
expected=$(python3 -c "import xml.etree.ElementTree as ET; print(ET.parse('modules/GephiAssistant/pom.xml').findtext('{*}version'))")
echo "Testing Gephi $version in $work"
mkdir "$work/runtime"
cp -a "$QA_RUNTIME"/{platform,gephi,extra,etc,bin} "$work/runtime/"
# Desktop QA may have registered its development cluster. Do not load it.
python3 - "$work/runtime/etc/gephi.clusters" <<'PY'
from pathlib import Path
import sys
p=Path(sys.argv[1])
p.write_text(''.join(line for line in p.read_text().splitlines(True) if line.strip() != 'plugins'))
PY
"$jdk/bin/javac" -proc:none -d "$work" -cp "$work/runtime/platform/modules/*:$work/runtime/platform/lib/*" scripts/qa/{InstallCheck,InstallProbe}.java
printf 'Premain-Class: qa.InstallProbe\n\n' >"$work/manifest"
"$jdk/bin/jar" cfm "$work/agent.jar" "$work/manifest" -C "$work" qa/InstallProbe.class
"$jdk/bin/jar" cf "$work/checker.jar" -C "$work" qa/InstallCheck.class
Xvfb -displayfd 3 -screen 0 1280x960x24 3>"$work/display" >"$work/xvfb.log" 2>&1 & xvfb=$!
stop_gephi() {
    if [[ -n ${gephi:-} ]]; then
        kill "$gephi" 2>/dev/null || true
        wait "$gephi" 2>/dev/null || true
        gephi=''
    fi
}
trap 'stop_gephi; kill "$xvfb" 2>/dev/null || true' EXIT
for i in {1..100}; do if [[ -s "$work/display" ]]; then break; fi; sleep .1; done
test -s "$work/display"
export DISPLAY=":$(cat "$work/display")"
scenario() {
    local mode=$1 profile="$work/$2" nbm=$3 revision=$4 out="$work/$1"
    mkdir -p "$out"
    "$work/runtime/bin/gephi" --jdkhome "$jdk" --locale en:US --userdir "$profile/user" --cachedir "$profile/cache" \
      -J-Xmx1g -J-Djava.util.prefs.userRoot="$profile/prefs" -J-Dqa.result="$out" -J-Dqa.mode="$mode" \
      -J-Dqa.version="$revision" -J-Dqa.file="$nbm" -J-javaagent:"$work/agent.jar"="$work/checker.jar" >"$out/gephi.log" 2>&1 & gephi=$!
    for i in {1..120}; do
        if [[ -s "$out/pass" || -s "$out/fail" ]] || ! kill -0 "$gephi" 2>/dev/null; then break; fi
        sleep 1
    done
    stop_gephi
    if [[ -s "$out/fail" ]]; then cat "$out/fail"; return 1; fi
    if [[ ! -s "$out/pass" ]]; then tail -20 "$out/gephi.log"; return 1; fi
    cat "$out/pass"
}
scenario install fresh-profile "$candidate" "$expected"
scenario fresh fresh-profile "$candidate" "$expected"
scenario baseline upgrade-profile "$old" 0.2.1
scenario upgrade upgrade-profile "$candidate" "$expected"
scenario updated upgrade-profile "$candidate" "$expected"
