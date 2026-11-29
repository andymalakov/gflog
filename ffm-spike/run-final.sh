#!/usr/bin/env bash
# Final A/B: the current build vs. the original Unsafe baseline jar, interleaved in one session.
set -euo pipefail

JAVA=${JAVA:-/usr/lib/jvm/java-25-amazon-corretto/bin/java}
DIR=$(cd "$(dirname "$0")" && pwd)
OUT=$DIR/results/${RESULTS:-final}
BASELINE_JAR=${BASELINE_JAR:-$DIR/results/baseline/benchmarks.jar}
CURRENT_JAR=$OUT/benchmarks.jar

mkdir -p "$OUT"
cp "$DIR/../gflog-benchmark/build/libs/gflog-benchmark-3.0.0-SNAPSHOT-all.jar" "$CURRENT_JAR"

for round in $(seq 1 "${ROUNDS:-2}"); do
    for side in original stage4; do
        jar=$([ "$side" = original ] && echo "$BASELINE_JAR" || echo "$CURRENT_JAR")
        "$JAVA" -jar "$jar" 'GflogThroughputBenchmark\.(entry1Arg|template5Args)$' -wi 3 -w 1s -i 5 -r 1s -f 2 \
            -p config=noop,file -p encoding=ASCII -rf json -rff "$OUT/$side-r$round.json" | tee "$OUT/$side-r$round.log"
    done
done
