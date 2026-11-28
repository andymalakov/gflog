#!/usr/bin/env bash
# Stage 0 baseline: the current sun.misc.Unsafe implementation running on JDK 25.
set -euo pipefail

JAVA=${JAVA:-/usr/lib/jvm/java-25-amazon-corretto/bin/java}
DIR=$(cd "$(dirname "$0")" && pwd)
OUT=$DIR/results/baseline
JAR=$OUT/benchmarks.jar

mkdir -p "$OUT"
cp "$DIR/../gflog-benchmark/build/libs/gflog-benchmark-3.0.0-SNAPSHOT-all.jar" "$JAR"
cd "$OUT"

COMMON=(-wi 3 -w 2s -i 5 -r 2s -f 2 -prof gc)

run() {
    local name=$1
    local jvmArg=$2

    "$JAVA" -jar "$JAR" 'LogEntryBenchmark\.(ascii|utf8)$' "${COMMON[@]}" \
        -jvmArgsAppend "$jvmArg" -rf json -rff "$OUT/$name-entry.json" | tee "$OUT/$name-entry.log"

    "$JAVA" -jar "$JAR" 'GflogThroughputBenchmark\.(entry1Arg|entry10Args|template5Args)$' "${COMMON[@]}" \
        -p config=noop,file -p encoding=ASCII \
        -jvmArgsAppend "$jvmArg" -rf json -rff "$OUT/$name-throughput.json" | tee "$OUT/$name-throughput.log"
}

run default "-Dgflog.bounds.check=true"
run bounds-off "-Dgflog.bounds.check=false"
run unsafe-allow "--sun-misc-unsafe-memory-access=allow"
