#!/usr/bin/env bash
# Stage 3b A/B: SegmentBuffer on the consumer side vs. the stage 3a jar, interleaved in one session.
# The noop throughput run does not touch the consumer and serves as a control.
set -euo pipefail

JAVA=${JAVA:-/usr/lib/jvm/java-25-amazon-corretto/bin/java}
DIR=$(cd "$(dirname "$0")" && pwd)
OUT=$DIR/results/${RESULTS:-stage3b}
BASELINE_JAR=${BASELINE_JAR:-$DIR/results/stage3a/benchmarks.jar}
CURRENT_JAR=$OUT/benchmarks.jar

mkdir -p "$OUT"
cp "$DIR/../gflog-benchmark/build/libs/gflog-benchmark-3.0.0-SNAPSHOT-all.jar" "$CURRENT_JAR"
cd "$OUT"

COMMON=(-wi 3 -w 1s -i 5 -r 1s -f 2 -prof gc)

run() {
    local name=$1
    local jar=$2

    "$JAVA" -jar "$jar" 'TemplateLayoutBenchmark' "${COMMON[@]}" \
        -rf json -rff "$OUT/$name-layout.json" | tee "$OUT/$name-layout.log"

    "$JAVA" -jar "$jar" 'GflogThroughputBenchmark\.(entry1Arg|template5Args)$' "${COMMON[@]}" \
        -p config=file -p encoding=ASCII,UTF-8 -rf json -rff "$OUT/$name-file.json" | tee "$OUT/$name-file.log"

    "$JAVA" -jar "$jar" 'GflogThroughputBenchmark\.(entry1Arg|template5Args)$' "${COMMON[@]}" \
        -p config=noop -p encoding=ASCII -rf json -rff "$OUT/$name-noop.json" | tee "$OUT/$name-noop.log"
}

for round in $(seq 1 "${ROUNDS:-2}"); do
    run "stage3a-r$round" "$BASELINE_JAR"
    run "stage3b-r$round" "$CURRENT_JAR"
done
