#!/usr/bin/env python3
"""Convert a Blockbench .bbmodel (bedrock format) into Tailbound geometry JSON.

Blockbench space: +Y up, model faces -Z, absolute coordinates, feet at y=0.
Tailbound/vanilla ModelPart space: +Y down, model faces -Z, cube coords are
relative to the owning group's pivot.
"""
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "model" / "dragon.bbmodel"
DST = ROOT / "src" / "client" / "resources" / "assets" / "tailbound" / "geometry" / "dragon.json"

# player-model bindings: id -> (parent bone, pivot of parent bone in Blockbench world space)
BONES = {
    "head": (0, 24, 0),
    "body": (0, 24, 0),
    "tail_1": (0, 14, 2),
    "tail_2": (0, 10.5, 7),
    "tail_3": (0, 7, 12),
    "tail_4": (0, 4, 17),
}
ATTACH = {
    "horns": "head",
    "snout": "head",
    "tail_1": "body",
    "tail_2": "tail_1",
    "tail_3": "tail_2",
    "tail_4": "tail_3",
    "wing_left": "body",
    "wing_right": "body",
}


def material(name: str) -> str:
    if name.startswith("horn_"):
        return "horn"
    if name.startswith("membrane_"):
        return "membrane"
    if name.startswith("scale_"):
        return "scale"
    if name.startswith("dark_"):
        return "dark"
    raise ValueError(f"unknown material for cube {name}")


def main():
    data = json.loads(SRC.read_text())
    groups = {g["uuid"]: g for g in data["groups"]}
    elements = {e["uuid"]: e for e in data["elements"]}

    # hierarchy lives in the outliner, not in group.children
    membership = {}
    for node in data["outliner"]:
        if isinstance(node, dict) and "uuid" in node:
            for child in node.get("children", []):
                uid = child["uuid"] if isinstance(child, dict) else child
                membership[uid] = groups[node["uuid"]]["name"]

    out = {"groups": []}
    for g in data["groups"]:
        name = g["name"]
        parent = ATTACH[name]
        pv = BONES[parent]
        origin = g["origin"]
        pivot = [origin[0] - pv[0], -(origin[1] - pv[1]), origin[2] - pv[2]]

        cubes = []
        for e in data["elements"]:
            if membership.get(e["uuid"]) != name:
                continue
            fx, fy, fz = e["from"]
            tx, ty, tz = e["to"]
            ox, oy, oz = origin
            cubes.append({
                "name": e["name"],
                "material": material(e["name"]),
                # vanilla y-down relative to the group pivot
                "from": [fx - ox, oy - ty, fz - oz],
                "to": [tx - ox, oy - fy, tz - oz],
            })

        out["groups"].append({
            "id": name,
            "attach": parent,
            "pivot": pivot,
            "cubes": cubes,
        })

    DST.parent.mkdir(parents=True, exist_ok=True)
    DST.write_text(json.dumps(out, indent=2) + "\n")
    print(f"wrote {DST} ({sum(len(g['cubes']) for g in out['groups'])} cubes in {len(out['groups'])} groups)")


if __name__ == "__main__":
    sys.exit(main())
