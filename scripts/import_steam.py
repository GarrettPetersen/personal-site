"""Replace the complete public daily series from a private Steam Sales CSV."""
import argparse
import csv
import json
import os
import re
import tempfile
from datetime import date, datetime, timezone
from pathlib import Path
from zoneinfo import ZoneInfo

ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "src/data/steam-sales.json"
LAUNCH = date(2026, 11, 18)
MONEY = {
    "gross": "Gross Steam Sales (USD)",
    "returns": "Chargeback/Returns (USD)",
    "tax": "VAT/Tax (USD)",
    "store": "Net Steam Sales (USD)",
}


def units(value):
    """Steam exports four decimal places. Keep all digits until display."""
    if not re.fullmatch(r"-?\d{1,10}\.\d{4}", value):
        raise ValueError("Expected a signed four-decimal USD amount")
    return int(value.replace(".", ""))


def aggregate(file, as_of):
    if file.readline().strip() != "sep=,":
        raise ValueError("Expected Steam Sales CSV")
    period = re.fullmatch(r"Steam Sales data for .+: ([0-9-]+) - ([0-9-]+)", file.readline().strip())
    if not period or file.readline().strip():
        raise ValueError("Missing Steam report date range")
    start, end = map(date.fromisoformat, period.groups())
    if not as_of.tzinfo:
        raise ValueError("Provide an explicit time zone")
    cutoff = as_of.astimezone(ZoneInfo("America/Los_Angeles")).date()
    if start > LAUNCH or end < LAUNCH or end >= cutoff:
        raise ValueError("Export from launch through a complete Steam reporting day")
    reader = csv.reader(file, strict=True)
    headers = [field.strip() for field in next(reader)]
    required = {"Date", "Product(ID#)", "Product Name", "Game", "Type", *MONEY.values()}
    if not required.issubset(headers) or len(set(headers)) != len(headers):
        raise ValueError("Missing or duplicate Steam columns")
    if any("share" in h.lower() or "payout" in h.lower() for h in headers):
        raise ValueError("Review new revenue share columns before estimating proceeds")
    seen = set()
    days = {}
    for values in reader:
        if len(values) != len(headers):
            raise ValueError("Malformed Steam row")
        row = dict(zip(headers, values))
        if row["Type"] != "Steam" or row["Product(ID#)"] != "1575433":
            continue
        if any(row[k].replace("&amp;", "&") != "Marque & Reprisal" for k in ("Game", "Product Name")):
            raise ValueError("Unexpected base game package identity")
        day = date.fromisoformat(row["Date"])
        if not start <= day <= end:
            raise ValueError("Sale outside report range")
        if day < LAUNCH or tuple(values) in seen:
            continue
        seen.add(tuple(values))
        amounts = {key: units(row[column]) for key, column in MONEY.items()}
        if amounts["gross"] - amounts["returns"] + amounts["tax"] != amounts["store"]:
            raise ValueError(f"Net Steam Sales mismatch on {day}")
        totals = days.setdefault(day, dict.fromkeys(MONEY, 0))
        for key, amount in amounts.items():
            totals[key] += amount
    if len(days) != (end - LAUNCH).days + 1:
        raise ValueError("Incomplete release history. Missing dates cannot be assumed zero.")
    return {
        "asOf": as_of.astimezone(timezone.utc).isoformat().replace("+00:00", "Z"),
        "days": [{"date": day.isoformat(), **days[day]} for day in sorted(days)],
    }


def refresh(path, as_of, output=OUTPUT):
    path = path.resolve(strict=True)
    if ROOT in path.parents:
        raise ValueError("Keep the raw CSV outside the repository")
    if as_of > datetime.now(timezone.utc) or as_of.timestamp() > path.stat().st_mtime + 60:
        raise ValueError("Report timestamp is later than its download")
    with path.open(encoding="utf-8-sig", newline="") as file:
        report = aggregate(file, as_of)
    if output.exists():
        previous = json.loads(output.read_text())
        if report == previous:
            return
        if report["asOf"] <= previous["asOf"] or len(report["days"]) < len(previous["days"]):
            raise ValueError("Refusing stale, conflicting or shorter history")
    with tempfile.NamedTemporaryFile(dir=output.parent, mode="w", delete=False) as temp:
        json.dump(report, temp, indent=2)
        temp.write("\n")
    os.replace(temp.name, output)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("csv", type=Path)
    parser.add_argument("--as-of", required=True, help="Steam report cutoff in ISO 8601 with UTC offset")
    args = parser.parse_args()
    refresh(args.csv, datetime.fromisoformat(args.as_of.replace("Z", "+00:00")))
