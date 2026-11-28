#!/usr/bin/env bash
# Stage 2 A/B: LogBuffer on VarHandles over a MemorySegment vs. the Unsafe baseline jar, interleaved in one session.
# LogEntryBenchmark does not touch LogBuffer and serves as a control.
set -euo pipefail

JAVA=${JAVA:-/usr/lib/jvm/java-25-amazon-corretto/bin/java}
DIR=$(cd "$(dirname "$0")" && pwd)
OUT=$DIR/results/${RESULTS:-stage2}
BASELINE_JAR=${BASELINE_JAR:-$DIR/results/baseline/benchmarks.jar}
STAGE2_JAR=$OUT/benchmarks.jar

mkdir -p "$OUT"
cp "$DIR/../gflog-benchmark/build/libs/gflog-benchmark-3.0.0-SNAPSHOT-all.jar" "$STAGE2_JAR"
cd "$OUT"

COMMON=(-wi 3 -w 2s -i 5 -r 2s -f 2 -prof gc)

run() {
    local name=$1
    local jar=$2

    "$JAVA" -jar "$jar" 'GflogThroughputBenchmark\.(entry1Arg|entry10Args|template5Args)$' "${COMMON[@]}" \
        -p config=noop -p encoding=ASCII -rf json -rff "$OUT/$name-throughput.json" | tee "$OUT/$name-throughput.log"

    "$JAVA" -jar "$jar" 'GflogThroughputBenchmark\.entry1Arg$' "${COMMON[@]}" -t 4 \
        -p config=noop -p encoding=ASCII -rf json -rff "$OUT/$name-throughput-t4.json" | tee "$OUT/$name-throughput-t4.log"

    "$JAVA" -jar "$jar" 'LogEntryBenchmark\.(ascii|utf8)$' "${COMMON[@]}" \
        -rf json -rff "$OUT/$name-entry.json" | tee "$OUT/$name-entry.log"
}

for round in 1 2; do
    run "baseline-r$round" "$BASELINE_JAR"
    run "stage2-r$round" "$STAGE2_JAR"
done
