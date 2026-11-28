#!/usr/bin/env bash
# Stage 1 second follow-up: where the mixed-profile penalty comes from (H, A), V under a mixed profile (Vb),
# the harness control on the native path (DirectUsink), ByteBuffer bulk copy without a segment session (Bb).
set -euo pipefail

JAVA=${JAVA:-/usr/lib/jvm/java-25-amazon-corretto/bin/java}
DIR=$(cd "$(dirname "$0")" && pwd)
OUT=$DIR/results/stage1c
JAR=$OUT/benchmarks.jar

mkdir -p "$OUT"
cp "$DIR/../gflog-benchmark/build/libs/gflog-benchmark-3.0.0-SNAPSHOT-all.jar" "$JAR"
cd "$OUT"

"$JAVA" --enable-native-access=ALL-UNNAMED -cp "$JAR" com.epam.deltix.gflog.benchmark.ffm.FfmSelfCheck

COMMON=(-wi 3 -w 1s -i 5 -r 1s -f 2 -prof gc)

run() {
    local name=$1
    local regex=$2
    shift 2

    "$JAVA" -jar "$JAR" "ffm\.Ffm${name}Benchmark\.${regex}$" "${COMMON[@]}" "$@" \
        -rf json -rff "$OUT/$name.json" | tee "$OUT/$name.log"
}

run MixedProfile '(int8|ts)(F|H|A|Vb)'
run Formatting '(int8|ts)Direct(U|Usink)'
run Copy '(arrayToDirect|directToDirect)(U|Bb)' -p size=32,512
