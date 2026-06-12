#!/usr/bin/env python3
"""Offline ForzaDrive telemetry helpers for CSV exports."""

from __future__ import annotations

import argparse
import csv
from dataclasses import dataclass
from pathlib import Path


@dataclass
class Point:
    timestamp_ms: int
    pos_x: float
    pos_z: float
    speed_kmh: float
    gear: int
    throttle: int
    brake: int


def read_points(path: Path) -> list[Point]:
    with path.open(newline="", encoding="utf-8") as fh:
        return [
            Point(
                timestamp_ms=int(float(row["timestamp_ms"])),
                pos_x=float(row["pos_x"]),
                pos_z=float(row["pos_z"]),
                speed_kmh=float(row["speed_kmh"]),
                gear=int(float(row["gear"])),
                throttle=int(float(row["throttle"])),
                brake=int(float(row["brake"])),
            )
            for row in csv.DictReader(fh)
        ]


def detect_braking_zones(points: list[Point], min_speed_drop: float = 35.0) -> list[dict[str, float]]:
    zones: list[dict[str, float]] = []
    start: Point | None = None
    peak_speed = 0.0
    for point in points:
        braking = point.brake > 90
        if braking and start is None:
            start = point
            peak_speed = point.speed_kmh
        elif braking and start is not None:
            peak_speed = max(peak_speed, point.speed_kmh)
        elif not braking and start is not None:
            drop = peak_speed - point.speed_kmh
            if drop >= min_speed_drop:
                zones.append({
                    "timestamp_ms": start.timestamp_ms,
                    "pos_x": start.pos_x,
                    "pos_z": start.pos_z,
                    "entry_speed_kmh": peak_speed,
                    "exit_speed_kmh": point.speed_kmh,
                    "speed_drop_kmh": drop,
                })
            start = None
    return zones


def summarize(points: list[Point]) -> dict[str, float]:
    if not points:
        return {"points": 0, "max_speed_kmh": 0, "avg_speed_kmh": 0, "top_gear": 0}
    return {
        "points": len(points),
        "max_speed_kmh": max(p.speed_kmh for p in points),
        "avg_speed_kmh": sum(p.speed_kmh for p in points) / len(points),
        "top_gear": max(p.gear for p in points),
    }


def main() -> None:
    parser = argparse.ArgumentParser(description="Analyze a ForzaDrive CSV export.")
    parser.add_argument("csv_file", type=Path)
    args = parser.parse_args()
    points = read_points(args.csv_file)
    summary = summarize(points)
    zones = detect_braking_zones(points)
    print("ForzaDrive session summary")
    for key, value in summary.items():
        print(f"{key}: {value:.1f}" if isinstance(value, float) else f"{key}: {value}")
    print(f"braking_zones: {len(zones)}")
    for zone in zones[:10]:
        print(
            f"- {zone['timestamp_ms']} X={zone['pos_x']:.1f} Z={zone['pos_z']:.1f} "
            f"drop={zone['speed_drop_kmh']:.1f} km/h"
        )


if __name__ == "__main__":
    main()
