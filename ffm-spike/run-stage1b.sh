#!/usr/bin/env bash
# Stage 1 follow-up: fixed Usink control (byte[] base), V on a session-less direct buffer (Vb),
# global-scope segments (Fg), split heap/native classes under a mixed profile (F2, G).
# U, F and P are rerun as same-session references.
set -euo pipefail

JAVA=${JAVA:-/usr/lib/jvm/java-25-amazon-corretto/bin/java}
DIR=$(cd "$(dirname "$0")" && pwd)
OUT=$DIR/results/stage1b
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

run Formatting '(int8|ts)(ArrayU|ArrayUsink|ArrayP|DirectU|DirectF|DirectFg|DirectP|DirectV|DirectVb)'
run MixedProfile '(int8|ts)(U|F|F2|G)'
run Copy '(arrayToDirect|directToDirect)(U|F|Fg|P)' -p size=32,512
run Zero 'zero(U|F|Fg|P)Odd'
