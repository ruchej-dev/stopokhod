#!/usr/bin/env python3
"""Checks Macrobenchmark JSON output against benchmark/budgets.json.

Usage: check_benchmark_budget.py <budgets.json> <results file or directory> [...]
Exit code is non-zero when a metric is missing or over budget.
"""
from __future__ import annotations

import json
import sys
from pathlib import Path


def load_benchmarks(paths: list[str]) -> dict[str, dict]:
    benchmarks: dict[str, dict] = {}
    files: list[Path] = []
    for raw in paths:
        path = Path(raw)
        if path.is_dir():
            files.extend(sorted(path.rglob("*.json")))
        elif path.is_file():
            files.append(path)
        else:
            print(f"warning: benchmark results path not found: {path}", file=sys.stderr)
    for file in files:
        try:
            data = json.loads(file.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError):
            continue
        for benchmark in data.get("benchmarks", []):
            name = benchmark.get("name")
            if name:
                benchmarks[name] = benchmark
    return benchmarks


def metric_value(benchmark: dict, metric: str, stat: str) -> float | None:
    for group in ("metrics", "sampledMetrics"):
        values = benchmark.get(group, {})
        if metric in values:
            metric_data = values[metric]
            if stat in metric_data:
                return float(metric_data[stat])
    return None


def main() -> int:
    if len(sys.argv) < 3:
        print(__doc__, file=sys.stderr)
        return 2
    budgets = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))
    benchmarks = load_benchmarks(sys.argv[2:])
    if not benchmarks:
        print("error: no benchmark results found", file=sys.stderr)
        return 1

    failures: list[str] = []
    checked = 0
    for benchmark_name, metrics in budgets.items():
        benchmark = benchmarks.get(benchmark_name)
        if benchmark is None:
            failures.append(f"{benchmark_name}: benchmark result is missing")
            continue
        for metric, limits in metrics.items():
            for stat, limit in limits.items():
                value = metric_value(benchmark, metric, stat)
                if value is None:
                    failures.append(f"{benchmark_name}.{metric}.{stat}: metric is missing")
                    continue
                checked += 1
                status = "OK" if value <= limit else "FAIL"
                print(f"{status}: {benchmark_name}.{metric}.{stat} = {value:.2f} (budget <= {limit})")
                if value > limit:
                    failures.append(
                        f"{benchmark_name}.{metric}.{stat} = {value:.2f} exceeds budget {limit}",
                    )

    if failures:
        print("\nBenchmark budget violations:", file=sys.stderr)
        for failure in failures:
            print(f"  - {failure}", file=sys.stderr)
        return 1
    print(f"\nAll {checked} benchmark budget checks passed.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
