#!/usr/bin/env bash
# Final A/B: the current build vs. the original Unsafe baseline jar, interleaved in one session.
# The original runs with --sun-misc-unsafe-memory-access=allow, because the JDK 25 default (warn) adds a volatile
# read to every Unsafe memory access. SIDES="original original-warn current" also runs it with the default.
# LOG_FILE=/dev/null makes the file appender write there instead of a file on disk; both jars need a harness that
# reads benchmark.file. compare-final.py prints the paired change per round with a 95% confidence interval.
set -euo pipefail

JAVA=${JAVA:-/usr/lib/jvm/java-25-amazon-corretto/bin/java}
DIR=$(cd "$(dirname "$0")" && pwd)
OUT=$DIR/results/${RESULTS:-final}
BASELINE_JAR=${BASELINE_JAR:-$DIR/results/baseline/benchmarks.jar}
CURRENT_JAR=$OUT/benchmarks.jar

mkdir -p "$OUT"
cp "$DIR/../gflog-benchmark/build/libs/gflog-benchmark-4.0.0-SNAPSHOT-all.jar" "$CURRENT_JAR"

for round in $(seq 1 "${ROUNDS:-2}"); do
    for side in ${SIDES:-original current}; do
        jvm=()

        case $side in
            original) jar=$BASELINE_JAR; jvm+=(--sun-misc-unsafe-memory-access=allow) ;;
            original-warn) jar=$BASELINE_JAR ;;
            current) jar=$CURRENT_JAR ;;
            *) echo "unknown side: $side" >&2; exit 1 ;;
        esac

        if [ -n "${LOG_FILE:-}" ]; then
            jvm+=(-Dbenchmark.file="$LOG_FILE")
        fi

        args=()

        if [ ${#jvm[@]} -gt 0 ]; then
            args=(-jvmArgsAppend "${jvm[*]}")
        fi

        "$JAVA" -jar "$jar" 'GflogThroughputBenchmark\.(entry1Arg|template5Args)$' \
            -wi 3 -w "${ITERATION_TIME:-1s}" -i 5 -r "${ITERATION_TIME:-1s}" -f "${FORKS:-2}" \
            -p config=noop,file -p encoding=ASCII "${args[@]}" -rf json -rff "$OUT/$side-r$round.json" | tee "$OUT/$side-r$round.log"
    done
done
