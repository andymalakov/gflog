#!/usr/bin/env bash
# Stage 2 attribution: put back one piece of the old Unsafe behaviour at a time (temporary gflog.spike.* switches).
set -euo pipefail

JAVA=${JAVA:-/usr/lib/jvm/java-25-amazon-corretto/bin/java}
DIR=$(cd "$(dirname "$0")" && pwd)
OUT=$DIR/results/stage2-attribution
BASELINE_JAR=$DIR/results/baseline/benchmarks.jar
STAGE2_JAR=$OUT/benchmarks.jar

mkdir -p "$OUT"
cp "$DIR/../gflog-benchmark/build/libs/gflog-benchmark-3.0.0-SNAPSHOT-all.jar" "$STAGE2_JAR"
cd "$OUT"

COMMON=(-wi 3 -w 2s -i 5 -r 2s -f 3 -prof gc -p config=noop -p encoding=ASCII)
ACCESS=--enable-native-access=ALL-UNNAMED

run() {
    local name=$1
    local jar=$2
    local args=$3

    "$JAVA" -jar "$jar" 'GflogThroughputBenchmark\.(entry10Args|template5Args)$' "${COMMON[@]}" \
        -jvmArgsAppend "$ACCESS $args" -rf json -rff "$OUT/$name.json" | tee "$OUT/$name.log"
}

run baseline "$BASELINE_JAR" ""
run stage2 "$STAGE2_JAR" ""
run global-scope "$STAGE2_JAR" "-Dgflog.spike.globalScope=true"
run unsafe-copy "$STAGE2_JAR" "-Dgflog.spike.unsafeCopy=true"
run unsafe-zero "$STAGE2_JAR" "-Dgflog.spike.unsafeZero=true"
run all-three "$STAGE2_JAR" "-Dgflog.spike.globalScope=true -Dgflog.spike.unsafeCopy=true -Dgflog.spike.unsafeZero=true"
