#!/usr/bin/env python3
"""Convert Blockbench .bbmodel files (bedrock format) into Tailbound geometry JSON.

Usage: python3 tools/bbmodel_to_geometry.py [species ...]
With no arguments every configured species (dragon, fox, protogen) is converted.

Blockbench space: +Y up, model faces -Z, absolute coordinates, feet at y=0.
Tailbound/vanilla ModelPart space: +Y down, model faces -Z, cube coords are
relative to the owning group's pivot.
"""
import json
import math
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MODEL_DIR = ROOT / "model"
OUT_DIR = ROOT / "src" / "client" / "resources" / "assets" / "tailbound" / "geometry"


def species_config(src_name, bones, attach, materials):
    return {
        "src": MODEL_DIR / f"{src_name}.bbmodel",
        "dst": OUT_DIR / f"{src_name}.json",
        "bones": bones,
        "attach": attach,
        "materials": materials,
    }


# player-model bindings: group id -> pivot in Blockbench world space
SPECIES = {
    "dragon": species_config(
        "dragon",
        bones={
            "head": (0, 24, 0),
            "body": (0, 24, 0),
            "tail_1": (0, 14, 2),
            "tail_2": (0, 10.5, 7),
            "tail_3": (0, 7, 12),
            "tail_4": (0, 4, 17),
        },
        attach={
            "horns": "head",
            "snout": "head",
            "tail_1": "body",
            "tail_2": "tail_1",
            "tail_3": "tail_2",
            "tail_4": "tail_3",
            "wing_left": "body",
            "wing_right": "body",
        },
        materials={
            "scale": "scale",
            "horn": "horn",
            "membrane": "membrane",
            "dark": "dark",
        },
    ),
    "fox": species_config(
        "fox",
        bones={
            "head": (0, 24, 0),
            "body": (0, 24, 0),
            "tail_1": (0, 14.6, 2.0),
            "tail_2": (0, 12.6, 6.8),
            "tail_3": (0, 11.0, 11.8),
            "tail_4": (0, 9.6, 16.2),
        },
        attach={
            "ears": "head",
            "snout": "head",
            "tail_1": "body",
            "tail_2": "tail_1",
            "tail_3": "tail_2",
            "tail_4": "tail_3",
        },
        materials={
            "fur": "fur",
            "cream": "cream",
            "tip": "tip",
            "dark": "dark",
        },
    ),
    "protogen": species_config(
        "protogen",
        bones={
            "head": (0, 24, 0),
            "body": (0, 24, 0),
            "tail_1": (0, 14.5, 2.0),
            "tail_2": (0, 13.0, 7.2),
            "tail_3": (0, 11.8, 12.6),
            "tail_4": (0, 10.8, 17.6),
        },
        attach={
            "visor": "head",
            "ear_left": "head",
            "ear_right": "head",
            "visor_face_normal": "head",
            "visor_face_angry": "head",
            "tail_1": "body",
            "tail_2": "tail_1",
            "tail_3": "tail_2",
            "tail_4": "tail_3",
        },
        materials={
            "fur": "fur",
            "light": "light",
            "plate": "plate",
            "screen": "screen",
            "glow": "glow",
        },
    ),
}


def material(name: str, prefixes: dict) -> str:
    for prefix, mat in prefixes.items():
        if name.startswith(prefix + "_"):
            return mat
    raise ValueError(f"unknown material for cube {name!r}")


def convert(species: str, cfg: dict) -> None:
    data = json.loads(cfg["src"].read_text())
    groups = {g["uuid"]: g for g in data["groups"]}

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
        parent = cfg["attach"].get(name)
        if parent is None and (name.startswith("visor_panel_") or name == "visor_front_screen"):
            parent = "head"  # Blender-exported rotated visor panels hang on the head
        pv = cfg["bones"][parent]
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
                "material": material(e["name"], cfg["materials"]),
                # vanilla y-down relative to the group pivot
                "from": [fx - ox, oy - ty, fz - oz],
                "to": [tx - ox, oy - fy, tz - oz],
            })

        entry = {
            "id": name,
            "attach": parent,
            "pivot": pivot,
            "cubes": cubes,
        }
        rot = g.get("rotation") or [0, 0, 0]
        if any(abs(v) > 1e-9 for v in rot):
            # Blockbench (Y-up) -> vanilla (Y-down) is a reflection, so the
            # converted Euler ZYX angles are (-rx, ry, -rz).
            entry["rotation"] = [-math.radians(rot[0]), math.radians(rot[1]), -math.radians(rot[2])]
        out["groups"].append(entry)

    dst = cfg["dst"]
    dst.parent.mkdir(parents=True, exist_ok=True)
    dst.write_text(json.dumps(out, indent=2) + "\n")
    print(f"wrote {dst.relative_to(ROOT)} ({sum(len(g['cubes']) for g in out['groups'])} cubes in {len(out['groups'])} groups)")


def main() -> int:
    wanted = sys.argv[1:] or list(SPECIES)
    for species in wanted:
        if species not in SPECIES:
            print(f"unknown species {species!r}; available: {', '.join(SPECIES)}", file=sys.stderr)
            return 2
        convert(species, SPECIES[species])
    return 0


if __name__ == "__main__":
    sys.exit(main())
