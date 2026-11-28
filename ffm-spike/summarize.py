#!/usr/bin/env python3
"""Prints JMH JSON results as markdown tables: score, error, and gc.alloc.rate.norm per benchmark."""
import json
import sys


def rows(path):
    for r in json.load(open(path)):
        name = r["benchmark"].rsplit(".", 1)[-1]
        params = ",".join(f"{k}={v}" for k, v in (r.get("params") or {}).items())
        primary = r["primaryMetric"]
        alloc = r.get("secondaryMetrics", {}).get("gc.alloc.rate.norm", {}).get("score")
        yield name, params, primary["score"], primary["scoreError"], primary["scoreUnit"], alloc


def main():
    for path in sys.argv[1:]:
        print(f"\n### {path}\n")
        print("| benchmark | params | score | error | unit | alloc B/op |")
        print("|---|---|---:|---:|---|---:|")
        for name, params, score, error, unit, alloc in rows(path):
            alloc_text = "" if alloc is None else f"{alloc:.3f}"
            print(f"| {name} | {params} | {score:,.3f} | {error:,.3f} | {unit} | {alloc_text} |")


if __name__ == "__main__":
    main()
