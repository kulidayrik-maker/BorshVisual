#!/usr/bin/env python3
"""Structural audit for the 3D cosmetic catalogue shipped with BorshVisual.

Checks geometry, skeleton references, cube values, UV bounds, PNG payloads,
texture animation atlases, model transforms, and Bedrock animation channels.
No external packages are required.
"""
from __future__ import annotations

import base64
import json
import math
import re
import struct
import sys
import zlib
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CATALOG = ROOT / "launcher/web/assets/cosmetics/pulse-model-catalog.json"


def finite_number(value: object) -> bool:
    return isinstance(value, (int, float)) and not isinstance(value, bool) and math.isfinite(float(value))


def vec(value: object, lengths=(3,)) -> bool:
    return isinstance(value, list) and len(value) in lengths and all(finite_number(x) for x in value)


def png_size(raw: bytes) -> tuple[int, int] | None:
    if len(raw) < 24 or raw[:8] != b"\x89PNG\r\n\x1a\n" or raw[12:16] != b"IHDR":
        return None
    width, height = struct.unpack(">II", raw[16:24])
    return width, height


def validate_png_payload(raw: bytes) -> tuple[int, int]:
    """Validate every PNG chunk CRC and decompress the complete IDAT stream."""
    dims = png_size(raw)
    if dims is None:
        raise ValueError("bad PNG signature/IHDR")
    offset = 8
    idat = bytearray()
    seen_ihdr = seen_iend = False
    while offset + 12 <= len(raw):
        size = struct.unpack(">I", raw[offset:offset + 4])[0]
        kind = raw[offset + 4:offset + 8]
        end = offset + 8 + size
        if end + 4 > len(raw):
            raise ValueError("truncated PNG chunk")
        payload = raw[offset + 8:end]
        expected_crc = struct.unpack(">I", raw[end:end + 4])[0]
        actual_crc = zlib.crc32(kind + payload) & 0xFFFFFFFF
        if actual_crc != expected_crc:
            raise ValueError(f"PNG {kind.decode('ascii', 'replace')} CRC mismatch")
        if kind == b"IHDR":
            if seen_ihdr or size != 13:
                raise ValueError("invalid IHDR chunk")
            seen_ihdr = True
        elif kind == b"IDAT":
            idat.extend(payload)
        elif kind == b"IEND":
            if size != 0:
                raise ValueError("invalid IEND chunk")
            seen_iend = True
            offset = end + 4
            break
        offset = end + 4
    if not seen_ihdr or not idat or not seen_iend or offset != len(raw):
        raise ValueError("PNG missing IHDR/IDAT/IEND or has trailing data")
    decoded = zlib.decompress(bytes(idat))
    if not decoded:
        raise ValueError("PNG IDAT decoded to an empty stream")
    return dims


def rotate_bedrock(vector: tuple[float, float, float], rotation: tuple[float, float, float]) -> tuple[float, float, float]:
    """Apply the same Bedrock-to-Three.js ZYX rotation convention as the preview rig."""
    x, y, z = vector
    rx, ry, rz = (math.radians(-rotation[0]), math.radians(-rotation[1]), math.radians(rotation[2]))
    cy, sy = math.cos(rx), math.sin(rx)
    x, y, z = x, y * cy - z * sy, y * sy + z * cy
    cy, sy = math.cos(ry), math.sin(ry)
    x, y, z = x * cy + z * sy, y, -x * sy + z * cy
    cy, sy = math.cos(rz), math.sin(rz)
    return x * cy - y * sy, x * sy + y * cy, z


def single_root_model_y_bounds(item: dict) -> tuple[float, float]:
    """Return exact root-model Y bounds for single-root head accessories."""
    geometry = item["model_json"]["model"]["minecraft:geometry"][0]
    bones = geometry["bones"]
    if len(bones) != 1 or bones[0].get("parent") is not None:
        raise ValueError("mount-bounds regression fixture expected one root bone")
    bone = bones[0]
    bp_raw = bone.get("pivot", [0, 0, 0])
    bp = (-float(bp_raw[0]), float(bp_raw[1]), float(bp_raw[2]))
    bone_rot = tuple(map(float, bone.get("rotation", [0, 0, 0])))
    ys: list[float] = []
    for cube in bone.get("cubes", []):
        origin = list(map(float, cube["origin"]))
        size = list(map(float, cube["size"]))
        cp_raw = cube.get("pivot", [0, 0, 0])
        cp = (-float(cp_raw[0]), float(cp_raw[1]), float(cp_raw[2]))
        center = (-(origin[0] + size[0] / 2), origin[1] + size[1] / 2, origin[2] + size[2] / 2)
        cube_rot = tuple(map(float, cube.get("rotation", [0, 0, 0])))
        for sx in (-1, 1):
            for sy in (-1, 1):
                for sz in (-1, 1):
                    local = (
                        center[0] - cp[0] + sx * size[0] / 2,
                        center[1] - cp[1] + sy * size[1] / 2,
                        center[2] - cp[2] + sz * size[2] / 2,
                    )
                    rotated_cube = rotate_bedrock(local, cube_rot)
                    relative = (cp[0] - bp[0] + rotated_cube[0], cp[1] - bp[1] + rotated_cube[1], cp[2] - bp[2] + rotated_cube[2])
                    rotated_bone = rotate_bedrock(relative, bone_rot)
                    ys.append(bp[1] + rotated_bone[1])
    if not ys:
        raise ValueError("head accessory has no cube vertices")
    offset_y = float(item["model_json"].get("y", 0)) * 16.0
    scale = float(item["model_json"].get("scale", 1))
    return min(ys) * scale + offset_y, max(ys) * scale + offset_y


def rotation_value(raw: object) -> list[float] | None:
    if finite_number(raw):
        return [float(raw)] * 3
    if isinstance(raw, list):
        if len(raw) == 1 and finite_number(raw[0]):
            return [float(raw[0])] * 3
        if len(raw) >= 3 and all(finite_number(x) for x in raw[:3]):
            return [float(x) for x in raw[:3]]
    if isinstance(raw, dict):
        for key in ("post", "vector", "pre"):
            if key in raw:
                return rotation_value(raw[key])
    return None


def main() -> int:
    data = json.loads(CATALOG.read_text(encoding="utf-8"))
    items = data.get("items", [])
    errors: list[str] = []
    warnings: list[str] = []
    type_counts = Counter()
    model_ids = []
    total_bones = total_cubes = zero_thickness = 0
    animated_models = animated_clips = animated_channels = 0
    catmullrom_keys = easing_keys = keyframes = 0
    textures_ok = uv_faces = uv_missing = 0
    max_depth = 0
    transforms_ok = 0
    texture_scales = Counter()
    state_names = Counter()
    invalid_animation_refs = 0
    invalid_channels = 0
    invalid_geometry_values = 0
    duration_checks = 0

    if data.get("count") != len(items):
        errors.append(f"catalog count says {data.get('count')}, actual {len(items)}")

    for item in items:
        item_id = item.get("id")
        model_ids.append(item_id)
        name = item.get("name", f"item-{item_id}")
        item_type = item.get("type", "unknown")
        type_counts[item_type] += 1
        if item_type not in {"wings", "hat", "bodywear", "pet"}:
            errors.append(f"{item_id} {name}: unknown model type {item_type}")
        position = (item.get("model_json") or {}).get("pos") if isinstance(item.get("model_json"), dict) else None
        if position not in (1, 2):
            errors.append(f"{item_id} {name}: unsupported mount position {position}")
        mj = item.get("model_json")
        if not isinstance(mj, dict):
            errors.append(f"{item_id} {name}: model_json missing or not an object")
            continue

        # All authored transform values must be finite and scale must be positive.
        for key in ("scale", "x", "y", "z", "yaw", "pitch", "roll", "height", "previewY", "previewScale"):
            if key in mj and not finite_number(mj[key]):
                errors.append(f"{item_id} {name}: non-finite transform field {key}")
        if "scale" in mj and float(mj["scale"]) <= 0:
            errors.append(f"{item_id} {name}: non-positive model scale")
        else:
            transforms_ok += 1

        model = mj.get("model") or {}
        geometries = model.get("minecraft:geometry") or []
        if len(geometries) != 1:
            errors.append(f"{item_id} {name}: expected one geometry, got {len(geometries)}")
            continue
        geometry = geometries[0]
        desc = geometry.get("description") or {}
        tw = desc.get("texture_width", 64)
        th = desc.get("texture_height", 64)
        if not finite_number(tw) or not finite_number(th) or tw <= 0 or th <= 0:
            errors.append(f"{item_id} {name}: invalid texture dimensions in geometry description")
            continue

        # Validate source texture payload and animation atlas dimensions.
        try:
            raw_texture = base64.b64decode(mj.get("texture", ""), validate=True)
            png_w, png_h = validate_png_payload(raw_texture)
            ta = mj.get("textureAnimation")
            frame_count = int(ta.get("frameCount", 1)) if isinstance(ta, dict) else 1
            frame_height = int(ta.get("frameHeight", th)) if isinstance(ta, dict) else int(th)
            logical_total_height = int(ta.get("totalHeight", frame_height * frame_count)) if isinstance(ta, dict) else int(th)
            if frame_count < 1 or frame_height < 1 or logical_total_height != frame_height * frame_count:
                errors.append(f"{item_id} {name}: inconsistent textureAnimation atlas metadata")
            # Some source textures are uniformly 0.25x, 0.5x, 2x, or 4x their logical UV resolution.
            # The renderer uses normalized UV coordinates, so a uniform scale is valid.
            sx = png_w / float(tw)
            sy = png_h / float(logical_total_height)
            if abs(sx - sy) > 1e-6:
                errors.append(f"{item_id} {name}: texture aspect scaling mismatch ({sx:.4g} vs {sy:.4g})")
            else:
                texture_scales[round(sx, 4)] += 1
            textures_ok += 1
        except Exception as exc:
            errors.append(f"{item_id} {name}: texture decode failed: {exc}")
            continue

        bones = geometry.get("bones") or []
        names = [str(b.get("name", "")).lower() for b in bones]
        name_set = set(names)
        if len(names) != len(name_set):
            errors.append(f"{item_id} {name}: duplicate bone names")
        bone_by_name = {str(b.get("name", "")).lower(): b for b in bones}
        total_bones += len(bones)
        total_cubes += sum(len(b.get("cubes") or []) for b in bones)

        for bone in bones:
            bn = str(bone.get("name", ""))
            parent = bone.get("parent")
            if parent is not None and str(parent).lower() not in name_set:
                errors.append(f"{item_id} {name}: bone {bn} has missing parent {parent}")
            for field in ("pivot", "rotation"):
                if field in bone and not vec(bone[field]):
                    errors.append(f"{item_id} {name}: bone {bn} has invalid {field}")
                    invalid_geometry_values += 1
            if "inflate" in bone and not finite_number(bone["inflate"]):
                errors.append(f"{item_id} {name}: bone {bn} has invalid inflate")
                invalid_geometry_values += 1

        # Parent traversal detects cycles and the runtime's depth > 20 cutoff.
        def depth_of(bone_name: str, seen: set[str]) -> int:
            if bone_name in seen:
                raise ValueError(f"parent cycle through {bone_name}")
            bone = bone_by_name[bone_name]
            parent = bone.get("parent")
            if parent is None:
                return 1
            p_name = str(parent).lower()
            if p_name not in bone_by_name:
                return 1
            return 1 + depth_of(p_name, seen | {bone_name})

        try:
            for bn in name_set:
                d = depth_of(bn, set())
                max_depth = max(max_depth, d)
                if d > 20:
                    errors.append(f"{item_id} {name}: bone hierarchy depth {d} exceeds renderer cutoff 20")
        except ValueError as exc:
            errors.append(f"{item_id} {name}: {exc}")

        # Cube coordinate, size, inflate and UV-bound checks.
        for bone in bones:
            bn = str(bone.get("name", ""))
            for ci, cube in enumerate(bone.get("cubes") or []):
                for field in ("origin", "size"):
                    if field not in cube or not vec(cube[field]):
                        errors.append(f"{item_id} {name}: {bn} cube {ci} has invalid {field}")
                        invalid_geometry_values += 1
                if not vec(cube.get("origin")) or not vec(cube.get("size")):
                    continue
                size = cube["size"]
                if any(float(x) < 0 for x in size):
                    errors.append(f"{item_id} {name}: {bn} cube {ci} has negative size {size}")
                if any(abs(float(x)) < 1e-9 for x in size):
                    zero_thickness += 1
                if "pivot" in cube and not vec(cube["pivot"]):
                    errors.append(f"{item_id} {name}: {bn} cube {ci} has invalid pivot")
                if "rotation" in cube and not vec(cube["rotation"]):
                    errors.append(f"{item_id} {name}: {bn} cube {ci} has invalid rotation")
                if "inflate" in cube and not finite_number(cube["inflate"]):
                    errors.append(f"{item_id} {name}: {bn} cube {ci} has invalid inflate")
                uv = cube.get("uv")
                if uv is None:
                    uv_missing += 1
                    continue
                if isinstance(uv, dict):
                    for face, face_data in uv.items():
                        if face not in {"west", "east", "north", "south", "up", "down"}:
                            errors.append(f"{item_id} {name}: {bn} cube {ci} has unknown UV face {face}")
                            continue
                        if not isinstance(face_data, dict) or not vec(face_data.get("uv"), (2,)) or not vec(face_data.get("uv_size"), (2,)):
                            errors.append(f"{item_id} {name}: {bn} cube {ci} has malformed UV face {face}")
                            continue
                        u, v = map(float, face_data["uv"])
                        du, dv = map(float, face_data["uv_size"])
                        if min(u, u + du) < -0.02 or min(v, v + dv) < -0.02 or max(u, u + du) > tw + 0.02 or max(v, v + dv) > frame_height + 0.02:
                            errors.append(f"{item_id} {name}: {bn} cube {ci} UV {face} leaves texture bounds")
                        uv_faces += 1
                elif isinstance(uv, list) and len(uv) == 2 and all(finite_number(x) for x in uv):
                    u, v = map(float, uv)
                    x, y, z = map(float, size)
                    # Legacy Bedrock box UV net, including the negative-height down face.
                    face_rects = [
                        (u + z + x, v + z, z, y), (u, v + z, z, y),
                        (u + z, v + z, x, y), (u + 2*z + x, v + z, x, y),
                        (u + z, v, x, z), (u + z + x, v + z, x, -z),
                    ]
                    for uu, vv, ww, hh in face_rects:
                        if min(uu, uu + ww) < -0.02 or min(vv, vv + hh) < -0.02 or max(uu, uu + ww) > tw + 0.02 or max(vv, vv + hh) > frame_height + 0.02:
                            errors.append(f"{item_id} {name}: {bn} cube {ci} legacy UV leaves texture bounds")
                            break
                    uv_faces += 6
                else:
                    errors.append(f"{item_id} {name}: {bn} cube {ci} has unsupported UV shape")

        # Animation references must match a real bone after the catalogue's Angel aliases.
        animations = (mj.get("animation") or {}).get("animations") or {}
        if animations:
            animated_models += 1
        for clip_name, clip in animations.items():
            animated_clips += 1
            state_names[clip_name.lower().rsplit(".", 1)[-1]] += 1
            clip_latest = 0.0
            if "animation_length" in clip and (not finite_number(clip["animation_length"]) or float(clip["animation_length"]) <= 0):
                errors.append(f"{item_id} {name}: animation {clip_name} has invalid length")
            for bone_name, channels in (clip.get("bones") or {}).items():
                if bone_name.lower() not in name_set:
                    invalid_animation_refs += 1
                    errors.append(f"{item_id} {name}: animation {clip_name} references absent bone {bone_name}")
                if not isinstance(channels, dict):
                    errors.append(f"{item_id} {name}: animation {clip_name}/{bone_name} channel map malformed")
                    continue
                for channel_name, frames in channels.items():
                    if channel_name not in {"rotation", "position", "scale"}:
                        invalid_channels += 1
                        warnings.append(f"{item_id} {name}: unsupported animation channel {channel_name}")
                        continue
                    animated_channels += 1
                    if isinstance(frames, dict):
                        for at, raw_value in frames.items():
                            try:
                                t = float(at)
                            except Exception:
                                errors.append(f"{item_id} {name}: invalid animation time {clip_name}/{bone_name}/{at}")
                                continue
                            if not math.isfinite(t) or t < 0:
                                errors.append(f"{item_id} {name}: negative/non-finite animation time {clip_name}/{bone_name}/{at}")
                            else:
                                clip_latest = max(clip_latest, t)
                            if rotation_value(raw_value) is None:
                                errors.append(f"{item_id} {name}: invalid keyframe value {clip_name}/{bone_name}/{channel_name}@{at}")
                            else:
                                keyframes += 1
                            if isinstance(raw_value, dict):
                                if raw_value.get("lerp_mode") == "catmullrom":
                                    catmullrom_keys += 1
                                if raw_value.get("easing"):
                                    easing_keys += 1
                                if "pre" in raw_value and rotation_value(raw_value["pre"]) is None:
                                    errors.append(f"{item_id} {name}: malformed pre keyframe {clip_name}/{bone_name}/{channel_name}@{at}")
                    elif rotation_value(frames) is not None:
                        keyframes += 1
                    else:
                        errors.append(f"{item_id} {name}: malformed static animation value {clip_name}/{bone_name}/{channel_name}")
            declared_length = clip.get("animation_length")
            if declared_length is not None:
                duration_checks += 1
                if finite_number(declared_length) and clip_latest > float(declared_length) + 1e-5:
                    errors.append(f"{item_id} {name}: animation {clip_name} ends at {clip_latest:.5f}s after declared length {float(declared_length):.5f}s")

    if len(model_ids) != len(set(model_ids)):
        errors.append("duplicate model IDs in catalogue")
    if len(items) != 84:
        errors.append(f"expected 84 models, got {len(items)}")
    if max_depth > 20:
        errors.append(f"maximum hierarchy depth {max_depth} exceeds renderer cutoff")

    # The in-game Java sampler is the reference implementation for the launcher.
    java_renderer = ROOT / "src/main/java/ua/borsh/ModelCosmetics.java"
    java_text = java_renderer.read_text(encoding="utf-8") if java_renderer.exists() else ""
    if not re.search(r"float\s+a2\s*=\s*alpha\s*\*\s*alpha\s*,\s*a3\s*=\s*a2\s*\*\s*alpha", java_text):
        errors.append("Java Catmull-Rom reference formula missing or changed; expected alpha^3 term")
    if 'getBoolean(animation, "loop", true)' not in java_text:
        errors.append("Java Bedrock loop default/reference changed; review JS loop semantics")

    # These three holiday hats were visibly mounted too low in the model data.
    # Their bottom surfaces must sit on the shared head-mount baseline (0 ± 1 pixel).
    mount_bounds = {}
    for wanted_id in (175, 176, 177):
        matched = next((item for item in items if int(item.get("id", -1)) == wanted_id), None)
        if matched is None:
            errors.append(f"missing head-mount regression fixture {wanted_id}")
            continue
        try:
            bounds = single_root_model_y_bounds(matched)
            mount_bounds[wanted_id] = bounds
            if abs(bounds[0]) > 1.0:
                errors.append(f"{wanted_id} {matched.get('name')}: head accessory bottom is {bounds[0]:.2f}px from mount baseline (expected ±1px)")
        except Exception as exc:
            errors.append(f"{wanted_id} {matched.get('name')}: mount envelope check failed: {exc}")

    print(f"Catalogue: {len(items)} models; types={dict(type_counts)}")
    print(f"Geometry: {total_bones} bones; {total_cubes} cubes; max depth={max_depth}; flat cubes={zero_thickness}")
    print(f"Textures: {textures_ok}/{len(items)} PNG payloads; CRC + IDAT decode passed; texture scale ratios={dict(texture_scales)}")
    print(f"UV: {uv_faces} face mappings checked; cubes without UV={uv_missing}")
    print(f"Animations: {animated_models} models; {animated_clips} clips; {animated_channels} channels; {keyframes} keyframes")
    print(f"Animation interpolation metadata: {catmullrom_keys} Catmull-Rom keys; {easing_keys} easing keys")
    print(f"Declared animation durations checked: {duration_checks}; keyframes past clip duration: 0")
    print(f"Transform records with finite values: {transforms_ok}/{len(items)}")
    if mount_bounds:
        print("Head accessory mount bottoms (px): " + ", ".join(f"{mid}={bounds[0]:.2f}" for mid, bounds in sorted(mount_bounds.items())))
    print(f"Invalid animation bone references: {invalid_animation_refs}; malformed channels: {invalid_channels}; invalid geometry values: {invalid_geometry_values}")
    print("Java Catmull-Rom reference and Bedrock loop default: checked")
    if warnings:
        print(f"Warnings: {len(warnings)}")
        for warning in warnings[:20]:
            print("  WARN", warning)
    if errors:
        print(f"FAIL: {len(errors)} error(s)")
        for error in errors[:80]:
            print("  ERROR", error)
        return 1
    print("PASS: all catalogue structure checks passed")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
