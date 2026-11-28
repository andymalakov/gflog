#!/usr/bin/env bash
# Stage 1: FFM/VarHandle micro-benchmarks against the current Unsafe code (benchmark.ffm package).
set -euo pipefail

JAVA=${JAVA:-/usr/lib/jvm/java-25-amazon-corretto/bin/java}
DIR=$(cd "$(dirname "$0")" && pwd)
OUT=$DIR/results/stage1
JAR=$OUT/benchmarks.jar

mkdir -p "$OUT"
cp "$DIR/../gflog-benchmark/build/libs/gflog-benchmark-3.0.0-SNAPSHOT-all.jar" "$JAR"
cd "$OUT"

"$JAVA" -version 2>&1 | tee "$OUT/java-version.txt"
"$JAVA" --enable-native-access=ALL-UNNAMED -cp "$JAR" com.epam.deltix.gflog.benchmark.ffm.FfmSelfCheck

COMMON=(-wi 3 -w 1s -i 5 -r 1s -f 2 -prof gc)

run() {
    local name=$1
    shift

    "$JAVA" -jar "$JAR" "ffm\.Ffm${name}Benchmark\." "${COMMON[@]}" "$@" \
        -rf json -rff "$OUT/$name.json" | tee "$OUT/$name.log"
}

run Formatting
run MixedProfile
run Copy
run Zero
