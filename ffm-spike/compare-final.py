#!/usr/bin/env python3
"""Paired comparison of run-final.sh results: the change of each side against the first side, round by round.

Usage: compare-final.py RESULTS_DIR [BASE_SIDE]
"""
import glob
import json
import math
import os
import statistics
import sys

# two-sided 95% Student's t for n - 1 degrees of freedom
T95 = {1: 12.706, 2: 4.303, 3: 3.182, 4: 2.776, 5: 2.571, 6: 2.447, 7: 2.365, 8: 2.306, 9: 2.262, 10: 2.228,
       11: 2.201, 12: 2.179, 13: 2.160, 14: 2.145, 15: 2.131, 19: 2.093, 20: 2.086, 29: 2.045}


def t95(df):
    return T95.get(df) or T95[max(k for k in T95 if k <= df)]


def main():
    directory = sys.argv[1]
    base = sys.argv[2] if len(sys.argv) > 2 else "original"
    scores = {}

    for path in glob.glob(os.path.join(directory, "*-r*.json")):
        side, round_ = os.path.basename(path)[:-5].rsplit("-r", 1)
        for result in json.load(open(path)):
            key = (result["benchmark"].rsplit(".", 1)[-1], result["params"]["config"])
            scores.setdefault(key, {}).setdefault(side, {})[int(round_)] = result["primaryMetric"]["score"]

    for key in sorted(scores):
        sides = scores[key]
        print(f"{key[0]} {key[1]}: {base} {statistics.mean(sides[base].values()) / 1e6:.2f}M ops/s")

        for side in sorted(s for s in sides if s != base):
            rounds = sorted(set(sides[side]) & set(sides[base]))
            changes = [(sides[side][r] / sides[base][r] - 1) * 100 for r in rounds]
            mean = statistics.mean(changes)
            interval = t95(len(changes) - 1) * statistics.stdev(changes) / math.sqrt(len(changes)) if len(changes) > 1 else float("nan")
            print(f"    {side}: {statistics.mean(sides[side][r] for r in rounds) / 1e6:.2f}M ops/s, "
                  f"{mean:+.1f}% ±{interval:.1f}% (95%, {len(changes)} rounds), "
                  f"per round {' '.join(f'{c:+.1f}' for c in changes)}")


if __name__ == "__main__":
    main()
