#!/usr/bin/env python3
"""Build a Gmsh volume mesh from axis-aligned boxes in plot-local coordinates."""

import argparse
import json
import math
from pathlib import Path

import gmsh


def load_boxes(path):
    data = json.loads(Path(path).read_text(encoding="utf-8-sig"))
    raw = data["boxes"] if isinstance(data, dict) else data
    boxes = []
    for index, box in enumerate(raw):
        if not isinstance(box, list) or len(box) != 6 or not all(
                isinstance(value, (int, float)) and math.isfinite(value) for value in box):
            raise ValueError(f"box {index} must be six finite numbers")
        min_x, min_y, min_z, max_x, max_y, max_z = map(float, box)
        if not (max_x > min_x and max_y > min_y and max_z > min_z):
            raise ValueError(f"box {index} has non-positive volume")
        boxes.append((min_x, min_y, min_z, max_x, max_y, max_z))
    if not boxes:
        raise ValueError("no boxes to mesh")
    return data if isinstance(data, dict) else {}, boxes


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("input", type=Path)
    parser.add_argument("--output", type=Path)
    parser.add_argument("--mesh-size", type=float)
    args = parser.parse_args()

    data, boxes = load_boxes(args.input)
    mesh_size = args.mesh_size or float(data.get("meshSize", 0.25))
    if not math.isfinite(mesh_size) or mesh_size <= 0.0:
        raise ValueError("mesh size must be finite and positive")
    output = args.output or Path(data.get("output", "sablecfs.msh"))

    gmsh.initialize()
    try:
        gmsh.option.setNumber("General.Terminal", 0)
        gmsh.model.add("sablecfs")
        occ = gmsh.model.occ
        volumes = [(3, occ.addBox(x0, y0, z0, x1 - x0, y1 - y0, z1 - z0))
                   for x0, y0, z0, x1, y1, z1 in boxes]
        if len(volumes) > 1:
            fused, _ = occ.fuse(volumes[:1], volumes[1:], removeObject=True, removeTool=True)
        else:
            fused = volumes
        occ.synchronize()

        solid_tags = sorted(tag for dimension, tag in fused if dimension == 3)
        if not solid_tags:
            raise RuntimeError("boolean union produced no solid volume")
        gmsh.model.addPhysicalGroup(3, solid_tags, 1, name="sablecfs_solid")
        gmsh.option.setNumber("Mesh.MeshSizeMin", mesh_size)
        gmsh.option.setNumber("Mesh.MeshSizeMax", mesh_size)
        gmsh.model.mesh.generate(3)
        gmsh.write(str(output))
        print(json.dumps({
            "output": str(output),
            "inputBoxes": len(boxes),
            "solidVolumes": len(solid_tags),
            "nodes": len(gmsh.model.mesh.getNodes()[0]),
        }))
    finally:
        gmsh.finalize()


if __name__ == "__main__":
    main()
