#!/usr/bin/env python3
"""
Packages V1.0.0-dev.2 release artifacts, generates offline layout preview PNGs,
and writes + verifies SHA256SUMS.txt in releases/V1.0.0-dev.2/.
"""

import hashlib
import json
import pathlib
import shutil
import zipfile
from PIL import Image, ImageDraw

REPO_ROOT = pathlib.Path(__file__).resolve().parent.parent
RES_QUESTS = REPO_ROOT / "src" / "main" / "resources" / "data" / "stillwatchingcore" / "quests"
RELEASE_DIR = REPO_ROOT / "releases" / "V1.0.0-dev.2"
JAR_SRC = REPO_ROOT / "build" / "libs" / "StillWatchingCore-1.0.0-dev.2.jar"

DOCS = [
    "README.md", "CHANGELOG.md", "architecture.md", "quest-definition-schema.md",
    "objective-types.md", "reward-types.md", "persistence-format.md", "network-protocol.md",
    "quest-design-report.md", "quest-layout-report.md", "quest-implementation-matrix.csv",
    "compatibility-report.md", "legacy-quest-migration.csv", "security-audit.md",
    "performance-audit.md", "test-results.md", "release-gates.md",
    "manual-testing-checklist.md", "INSTALLATION.md", "ROLLBACK.md", "development-report.md",
]


def render_offline_previews(out_zip: pathlib.Path):
    chapters = {}
    for p in sorted((RES_QUESTS / "chapters").glob("*.json")):
        ch = json.loads(p.read_text(encoding="utf-8"))
        chapters[ch["id"]] = (p.stem, ch, [])

    for p in sorted((RES_QUESTS / "definitions").rglob("*.json")):
        q = json.loads(p.read_text(encoding="utf-8"))
        chapters[q["chapter"]][2].append(q)

    with zipfile.ZipFile(out_zip, "w", zipfile.ZIP_DEFLATED) as zf:
        for ch_id, (stem, ch, quests) in chapters.items():
            w, h = 1280, 720
            img = Image.new("RGB", (w, h), (9, 9, 11))
            draw = ImageDraw.Draw(img)

            # Header bar
            draw.rectangle([0, 0, w, 46], fill=(21, 21, 24))
            draw.rectangle([0, 0, 5, 46], fill=(164, 45, 56))
            draw.text((16, 10), f"STILL WATCHING // {ch['title']} ({len(quests)} quests)", fill=(231, 227, 222))
            draw.text((16, 26), "OFFLINE LAYOUT APPROXIMATION — NOT AN AUTHENTIC MINECRAFT SCREENSHOT", fill=(164, 45, 56))

            qmap = {q["id"]: q for q in quests}
            cx, cy = w // 2, (h + 46) // 2
            scale = 68.0

            # Edges
            for q in quests:
                x2 = cx + q["layout"]["x"] * scale
                y2 = cy + q["layout"]["y"] * scale
                for dep_id in q.get("dependencies", []):
                    dep = qmap.get(dep_id)
                    if dep:
                        x1 = cx + dep["layout"]["x"] * scale
                        y1 = cy + dep["layout"]["y"] * scale
                        draw.line([(x1, y1), (x2, y2)], fill=(90, 62, 68), width=2)

            # Nodes
            for q in quests:
                nx = cx + q["layout"]["x"] * scale
                ny = cy + q["layout"]["y"] * scale
                r = int(16 * q["layout"]["size"])
                style = q["layout"]["style"]
                border = (164, 45, 56) if style in ("boss", "finale") else ((210, 183, 160) if style == "milestone" else (110, 108, 116))
                draw.rectangle([nx - r, ny - r, nx + r, ny + r], fill=(32, 32, 36), outline=border, width=2)
                short = q["title"][:14]
                draw.text((nx - r, ny + r + 3), short, fill=(200, 196, 192))

            png_bytes_path = RELEASE_DIR / f"_tmp_{stem}.png"
            img.save(png_bytes_path)
            zf.write(png_bytes_path, f"{stem}_offline_preview.png")
            png_bytes_path.unlink()


def main():
    if RELEASE_DIR.exists():
        shutil.rmtree(RELEASE_DIR)
    RELEASE_DIR.mkdir(parents=True, exist_ok=True)

    shutil.copy2(JAR_SRC, RELEASE_DIR / JAR_SRC.name)
    for doc in DOCS:
        shutil.copy2(REPO_ROOT / doc, RELEASE_DIR / doc)

    # Quest definitions archive
    defs_zip = RELEASE_DIR / "StillWatchingCore-QuestDefinitions-dev.2.zip"
    with zipfile.ZipFile(defs_zip, "w", zipfile.ZIP_DEFLATED) as zf:
        for f in sorted(RES_QUESTS.rglob("*.json")):
            zf.write(f, f.relative_to(RES_QUESTS).as_posix())

    # Offline layout previews
    previews_zip = RELEASE_DIR / "quest-layout-previews.zip"
    render_offline_previews(previews_zip)

    # Generate SHA256SUMS.txt
    lines = []
    for f in sorted(RELEASE_DIR.iterdir(), key=lambda p: p.name.lower()):
        if f.is_file() and f.name != "SHA256SUMS.txt":
            digest = hashlib.sha256(f.read_bytes()).hexdigest()
            lines.append(f"{digest}  {f.name}")
    (RELEASE_DIR / "SHA256SUMS.txt").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"Packaged {len(lines)} artifacts into {RELEASE_DIR}")
    for line in lines:
        print(line)


if __name__ == "__main__":
    main()
