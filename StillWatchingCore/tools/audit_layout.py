"""Check Archive board geometry in source and compare it with the released Dev.3 JAR.

Copyright 2026 SoumyajitXD
SPDX-License-Identifier: Apache-2.0
"""
import argparse
from collections import defaultdict
import itertools
import json
import math
from pathlib import Path
from zipfile import ZipFile

PROJECT = Path(__file__).resolve().parents[1]
ROOT = PROJECT / "src/main/resources/data/stillwatchingcore/quests"
DEV3 = PROJECT / "releases/V1.0.2-dev.3/StillWatchingCore-1.0.2-dev.3.jar"
GRID_PIXELS = 28
NODE_RADIUS = 12
BOARD_PADDING = 1.35


def source():
    return [json.loads(p.read_text(encoding="utf8")) for p in sorted((ROOT/"definitions").rglob("*.json"))]


def released(path):
    with ZipFile(path) as artifact:
        directory = "data/stillwatchingcore/quests/definitions/"
        return [json.loads(artifact.read(entry)) for entry in artifact.namelist()
                if entry.startswith(directory) and entry.endswith(".json")]


def chapter_groups(quests):
    grouped = defaultdict(list)
    for quest in quests:
        grouped[quest["chapter"]].append(quest)
    return grouped


def point(quest):
    return quest["layout"]["x"], quest["layout"]["y"]


def radius(quest):
    return NODE_RADIUS * quest["layout"]["size"] / GRID_PIXELS


def edges(nodes):
    all_ids = {node["id"] for node in nodes}
    return [(dep, quest["id"]) for quest in nodes for dep in quest["dependencies"] if dep in all_ids]


def board_bounds(nodes):
    return tuple(func(point(q)[axis] + direction * (radius(q) + BOARD_PADDING) for q in nodes)
                 for func, direction in [(min, -1), (max, 1)] for axis in (0, 1))


def segment_hits_box(a, b, center, extent):
    # The line intersects the rectangle when both axis intervals overlap on the segment.
    start, stop = 0., 1.
    for axis in (0, 1):
        delta = b[axis] - a[axis]
        minimum, maximum = center[axis] - extent, center[axis] + extent
        if delta == 0:
            if not minimum <= a[axis] <= maximum:
                return False
            continue
        u, v = (minimum - a[axis]) / delta, (maximum - a[axis]) / delta
        start, stop = max(start, min(u, v)), min(stop, max(u, v))
        if start > stop:
            return False
    return True


def edges_cross(a, b, c, d):
    def orientation(p, q, r):
        return (q[0]-p[0])*(r[1]-p[1]) - (q[1]-p[1])*(r[0]-p[0])
    return orientation(a, b, c)*orientation(a, b, d) < 0 and orientation(c, d, a)*orientation(c, d, b) < 0


def collisions(positions, radii, links, stroke):
    overlap = [(a, b) for a, b in itertools.combinations(positions, 2)
               if all(abs(positions[a][axis] - positions[b][axis]) <= radii[a] + radii[b] for axis in (0, 1))]
    obstruction = [(a, b, c) for a, b in links for c in positions if c not in (a, b)
                   and segment_hits_box(positions[a], positions[b], positions[c], radii[c] + stroke)]
    return overlap, obstruction


def geometry(quests, stroke):
    result = {}
    for chapter, nodes in chapter_groups(quests).items():
        positions = {quest["id"]: point(quest) for quest in nodes}
        radii = {quest["id"]: radius(quest) for quest in nodes}
        links = edges(nodes)
        overlaps, intersections = collisions(positions, radii, links, stroke)
        crossings = [(a, b, c, d) for (a, b), (c, d) in itertools.combinations(links, 2)
                     if len({a,b,c,d}) == 4 and edges_cross(*(positions[q] for q in (a,b,c,d)))]
        result[chapter] = (len(nodes), len(links), overlaps, intersections, crossings)
    return result


def viewports():
    for w, h in [(1280,720), (1366,768), (1920,1080)]:
        for scale in range(1, 1 + min(w // 320, h // 240)):
            gui_w, gui_h = math.ceil(w / scale), math.ceil(h / scale)
            for left, right in itertools.product([False, True], repeat=2):
                chapter = min(192, gui_w // (3 if right else 2)) if left else 0
                details = min(208, gui_w // (3 if left else 2)) if right else 0
                yield w, h, scale, left, right, gui_w-chapter-details, gui_h-56-24


def viewport_geometry(nodes, width, height):
    min_x, min_y, max_x, max_y = board_bounds(nodes)
    zoom = min(2.25, max(.15, min((width-10)/((max_x-min_x)*GRID_PIXELS),
                                  (height-10)/((max_y-min_y)*GRID_PIXELS))))
    factor = zoom * GRID_PIXELS
    mid_x, mid_y = (min_x+max_x)*.5, (min_y+max_y)*.5
    positions = {q["id"]: (math.floor(width//2 + (point(q)[0]-mid_x)*factor + .5),
                            math.floor(height//2 + (point(q)[1]-mid_y)*factor + .5)) for q in nodes}
    radii = {q["id"]:max(2, math.floor(radius(q)*factor + .5)) for q in nodes}
    left = math.floor(width//2 + (min_x-mid_x)*factor)
    right = math.ceil(width//2 + (max_x-mid_x)*factor)
    top = math.floor(height//2 + (min_y-mid_y)*factor)
    bottom = math.ceil(height//2 + (max_y-mid_y)*factor)
    outside_board = [qid for qid, (x,y) in positions.items()
                     if not left <= x-radii[qid]-2 <= x+radii[qid]+2 <= right
                     or not top <= y-radii[qid]-2 <= y+radii[qid]+2 <= bottom]
    overlap, obstruction = collisions(positions, radii, edges(nodes), 1)
    return zoom, (left,top,right,bottom), outside_board, overlap, obstruction


def verify_campaign(quests, baseline):
    assert len(quests) == len({q["id"] for q in quests}) == 256
    assert {q["id"] for q in quests} == {q["id"] for q in baseline}
    assert {q["id"]:q["legacy_id"] for q in quests if q.get("legacy_id")} == {
        q["id"]:q["legacy_id"] for q in baseline if q.get("legacy_id")}
    groups = chapter_groups(quests)
    chapters = [json.loads(path.read_text(encoding="utf8")) for path in (ROOT/"chapters").glob("*.json")]
    order = {chapter["id"]: chapter["order_index"] for chapter in chapters}
    assert set(order.values()) == set(range(8))
    assert len(groups) == 8 and set(groups) == set(order)
    assert all(len(nodes) == 32 for nodes in groups.values())
    by_id = {q["id"]:q for q in quests}
    assert all(q["dependencies"] == next(old["dependencies"] for old in baseline if old["id"] == q["id"]) for q in quests)
    done = set()
    while len(done) < len(quests):
        discovered = {q["id"] for q in quests if q["id"] not in done and set(q["dependencies"]) <= done}
        assert discovered, "Dependency cycle or unreachable quests"
        done.update(discovered)
    cross_chapter = 0
    for quest in quests:
        for dep_id in quest["dependencies"]:
            dep = by_id[dep_id]
            assert order[dep["chapter"]] <= order[quest["chapter"]]
            if quest["chapter"] != dep["chapter"]:
                cross_chapter += 1
            else:
                assert point(dep)[0] < point(quest)[0], (dep_id, quest["id"])
    return cross_chapter


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--baseline", default=DEV3, type=Path)
    params = parser.parse_args()
    current = source()
    baseline = released(params.baseline)
    before = geometry(baseline, 1 / GRID_PIXELS)
    after = geometry(current, 1 / GRID_PIXELS)
    for name, campaign in [("Dev.3", before), ("Dev.4", after)]:
        print(name)
        for chapter, (nodes, links, overlaps, blockages, crossings) in sorted(campaign.items()):
            print(f"{chapter}: {nodes} nodes, {links} same-chapter edges, {len(overlaps)} overlaps, "
                  f"{len(blockages)} unrelated edge/node intersections, {len(crossings)} crossings")
    total_before = sum(len(values[4]) for values in before.values())
    total_after = sum(len(values[4]) for values in after.values())
    assert total_after < total_before
    assert all(not values[2] and not values[3] for values in after.values())
    print(f"Strict edge crossings: {total_before} -> {total_after}")
    print(f"Cross-chapter links: {verify_campaign(current, baseline)}")
    print(f"Legacy quest IDs: {sum(bool(q.get('legacy_id')) for q in current)}")
    checked = 0
    for dimensions in viewports():
        w,h,scale,left,right,width,height = dimensions
        for chapter, nodes in chapter_groups(current).items():
            checked += 1
            zoom, (x0,y0,x1,y1), outside, overlaps, obstructions = viewport_geometry(nodes,width,height)
            assert not outside and not overlaps and 0 <= x0 < x1 <= width and 0 <= y0 < y1 <= height, (
                chapter, dimensions, zoom, outside, overlaps, (x0,y0,x1,y1))
    print(f"Fit-to-board and rectangular hitboxes: {checked} chapter/view/panel configurations")


if __name__ == '__main__':
    main()
