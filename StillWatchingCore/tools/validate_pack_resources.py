#!/usr/bin/env python3
"""
Still Watching Core — Offline Pack Resource & Datapack Validator (Phase C Deliverable).

Performs static offline validation on mod JARs, resource packs (.zip / directory),
and datapacks (.zip / directory).

Note: Static offline validation checks file structure, ResourceLocation syntax,
JSON well-formedness, obvious missing self-contained references, and known
worldgen/datapack hazards. It does NOT replace Minecraft's runtime ResourceManager
or Forge registry validation.
"""

from __future__ import annotations

import argparse
import json
import pathlib
import re
import sys
import zipfile
from dataclasses import dataclass, asdict
from typing import Iterable

VALID_RL_PATH = re.compile(r"^[a-z0-9/._-]+$")
VALID_NAMESPACE = re.compile(r"^[a-z0-9_.-]+$")


@dataclass
class ValidationFinding:
    severity: str  # ERROR, WARN, INFO
    category: str
    source: str
    resource: str
    message: str


def check_resource_path(source: str, entry: str, findings: list[ValidationFinding]) -> None:
    parts = entry.split("/", 2)
    if len(parts) < 3 or parts[0] not in ("assets", "data"):
        return
    ns, rest = parts[1], parts[2]
    if not rest or entry.endswith("/"):
        return
    if not VALID_NAMESPACE.match(ns):
        findings.append(ValidationFinding("ERROR", "invalid_namespace", source, entry,
                                          f"Invalid ResourceLocation namespace '{ns}'"))
    if not VALID_RL_PATH.match(rest):
        findings.append(ValidationFinding("ERROR", "invalid_path", source, entry,
                                          f"Invalid ResourceLocation path '{ns}:{rest}' (uppercase, spaces, or illegal chars)"))


def validate_json_content(source: str, entry: str, raw: bytes, findings: list[ValidationFinding]) -> object | None:
    try:
        return json.loads(raw.decode("utf-8"))
    except Exception as exc:
        findings.append(ValidationFinding("ERROR", "malformed_json", source, entry, f"JSON parse error: {exc}"))
        return None


def check_placed_feature(source: str, entry: str, obj: object, findings: list[ValidationFinding]) -> None:
    if not isinstance(obj, dict):
        return
    for p in obj.get("placement", []):
        if isinstance(p, dict) and p.get("type") == "minecraft:height_range":
            h = p.get("height", {})
            if isinstance(h, dict):
                mn = h.get("min_inclusive", {})
                mx = h.get("max_inclusive", {})
                if isinstance(mn, dict) and isinstance(mx, dict):
                    if "above_bottom" in mn and "absolute" in mx:
                        if mn["above_bottom"] > mx["absolute"]:
                            findings.append(ValidationFinding(
                                "WARN", "empty_height_range_risk", source, entry,
                                f"above_bottom={mn['above_bottom']} > absolute={mx['absolute']} in dimensions with min_y=0 (Nether/End)"
                            ))


def check_mcfunction(source: str, entry: str, raw: bytes, findings: list[ValidationFinding]) -> None:
    text = raw.decode("utf-8", errors="replace")
    for idx, line in enumerate(text.splitlines(), 1):
        stripped = line.strip()
        if not stripped or stripped.startswith("#"):
            continue
        if stripped == "check lol" or len(stripped.split()) == 1 and stripped in ("check", "test"):
            findings.append(ValidationFinding(
                "ERROR", "invalid_mcfunction", source, entry,
                f"Line {idx}: suspicious/unknown command '{stripped}'"
            ))


def scan_archive_or_dir(path: pathlib.Path, findings: list[ValidationFinding]) -> None:
    source = path.name
    if path.is_file() and path.suffix.lower() in (".jar", ".zip"):
        with zipfile.ZipFile(path) as zf:
            for entry in zf.namelist():
                if entry.endswith("/"):
                    continue
                check_resource_path(source, entry, findings)
                if entry.endswith(".json"):
                    obj = validate_json_content(source, entry, zf.read(entry), findings)
                    if obj is not None and "/worldgen/placed_feature/" in entry:
                        check_placed_feature(source, entry, obj, findings)
                elif entry.endswith(".mcfunction"):
                    check_mcfunction(source, entry, zf.read(entry), findings)
    elif path.is_dir():
        for file in path.rglob("*"):
            if file.is_dir():
                continue
            rel = file.relative_to(path).as_posix()
            check_resource_path(source, rel, findings)
            if file.suffix == ".json":
                obj = validate_json_content(source, rel, file.read_bytes(), findings)
                if obj is not None and "/worldgen/placed_feature/" in rel:
                    check_placed_feature(source, rel, obj, findings)
            elif file.suffix == ".mcfunction":
                check_mcfunction(source, rel, file.read_bytes(), findings)


def main(argv: Iterable[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Offline resource & datapack validator for Still Watching.")
    parser.add_argument("targets", nargs="+", help="Directories or .jar/.zip files to scan")
    parser.add_argument("--json-out", help="Optional path to write JSON report")
    args = parser.parse_args(list(argv) if argv is not None else None)

    findings: list[ValidationFinding] = []
    for t in args.targets:
        p = pathlib.Path(t)
        if not p.exists():
            print(f"[SKIP] Missing path: {p}", file=sys.stderr)
            continue
        if p.is_dir() and not (p / "assets").exists() and not (p / "data").exists():
            for child in sorted(p.iterdir()):
                if child.is_dir() or child.suffix.lower() in (".jar", ".zip"):
                    scan_archive_or_dir(child, findings)
        else:
            scan_archive_or_dir(p, findings)

    errors = sum(1 for f in findings if f.severity == "ERROR")
    warns = sum(1 for f in findings if f.severity == "WARN")
    print(f"Static scan complete: {len(findings)} findings ({errors} errors, {warns} warnings)")
    for f in findings[:50]:
        print(f"  [{f.severity}] {f.source} :: {f.resource} -> {f.message}")
    if len(findings) > 50:
        print(f"  ... ({len(findings) - 50} more findings)")

    if args.json_out:
        out_path = pathlib.Path(args.json_out)
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(json.dumps([asdict(f) for f in findings], indent=2), encoding="utf-8")

    return 0 if errors == 0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
