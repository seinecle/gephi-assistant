source scripts/qa/prepare-runtime.sh
QA_PLUGIN_JAR="$(python3 scripts/artifacts.py plugin)"
export QA_PLUGIN_JAR
cp -a modules/GephiAssistant/target/nbm/clusters/plugins "$QA_RUNTIME/"
if ! rg -q '^plugins$' "$QA_RUNTIME/etc/gephi.clusters"; then
    printf 'plugins\n' >> "$QA_RUNTIME/etc/gephi.clusters"
fi
echo "Testing Gephi $version with $jdk"
