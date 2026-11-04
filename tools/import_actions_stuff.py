"""Build a private Steve experiment from a locally supplied resource pack.

Only the local library receives pack content. Bedrock scripts/controllers are preserved
as source data, not advertised as supported BBS runtime behavior.
"""
import argparse
from decimal import Decimal
import hashlib
import json
from pathlib import Path
import re
import shutil


BONES = {
    "root": "anchor_low", "waist": "low_body", "body": "body", "head": "head",
    "rightarm": "right_arm", "leftarm": "left_arm", "rightleg": "right_leg",
    "leftleg": "left_leg", "rightitem": "right_arm_item", "leftitem": "left_arm_item",
}
CHANNELS = {"position": "translate", "rotation": "rotate", "scale": "scale"}


def adapt_expression(value):
    """Translate supported indexed queries without guessing at pack-specific variables."""
    if not isinstance(value, str):
        return value
    parts = re.split(r'''("(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*')''', value)
    for index in range(0, len(parts), 2):
        expression = re.sub(r"\b(?:q|query)\.ground_speed\b", "query.ground_speed_mps", parts[index], flags=re.IGNORECASE)
        parts[index] = re.sub(r"\b(?:q|query)\.position\(\s*([012])\s*\)",
                              lambda match: "query.position_" + "xyz"[int(match[1])], expression, flags=re.IGNORECASE)
    return "".join(parts)


def documents(path):
    """Read plain JSON records from the supplied BR archive without executing content."""
    raw = path.read_bytes()
    decoder = json.JSONDecoder()
    position = 0
    result = []
    while (start := raw.find(b'{"format_version"', position)) >= 0:
        text = raw[start:].decode("utf-8", errors="replace")
        value, end = decoder.raw_decode(text)
        result.append(value)
        position = start + len(text[:end].encode("utf-8"))
    return result


def vector(value):
    if isinstance(value, dict):
        return vector(value.get("post", value.get("vector", value.get("pre", 0))))
    if not isinstance(value, list):
        return [value, value, value]
    if len(value) != 3:
        raise ValueError("Animation vector must have three components")
    return value


def channel(value):
    if not isinstance(value, dict) or any(key in value for key in ["vector", "post", "pre"]):
        return [[0, "linear", *vector(value)]]
    frames = []
    for time, entry in sorted(value.items(), key=lambda pair: float(pair[0])):
        time = float(time)
        interpolation = "linear"
        if isinstance(entry, dict):
            interpolation = entry.get("lerp_mode", "linear")
            if "pre" in entry and "post" in entry and entry["pre"] != entry["post"] and time > 0:
                frames.append([max(0, time - 0.00001), interpolation, *vector(entry["pre"])])
        frames.append([time, interpolation, *vector(entry)])
    return frames


def convert(animation, available):
    groups = {}
    unmapped = []
    for name, transform in animation.get("bones", {}).items():
        # The duplicate rig is for another Bedrock render path, not a second transform.
        original = name.removeprefix("egjh9")
        if original != name and original in animation.get("bones", {}):
            continue
        destination = BONES.get(original, original)
        if destination not in available:
            unmapped.append(name)
            continue
        groups[destination] = {
            CHANNELS[key]: channel(value)
            for key, value in transform.items() if key in CHANNELS
        }
        if "relative_to" in transform:
            groups[destination]["relative_to"] = transform["relative_to"]
        for frames in groups[destination].values():
            if isinstance(frames, dict):
                continue
            for frame in frames:
                frame[2:] = [adapt_expression(value) for value in frame[2:]]
    length = animation.get("animation_length", 0)
    if not isinstance(length, (int, float)):
        length = 0
    last = max((frame[0] for group in groups.values() for frames in group.values() if isinstance(frames, list) for frame in frames), default=0)
    return {"duration": max(length, last, 1 if not last else 0), "groups": groups}, unmapped


def write_json(path, value):
    text = json.dumps(value, ensure_ascii=False, indent=2)
    # BBS's data reader accepts decimal notation, but not JSON exponent notation.
    text = re.sub(r'"(?:\\.|[^"\\])*"|(-?\d+(?:\.\d+)?[eE][+-]?\d+)',
                  lambda match: format(Decimal(match[1]), "f") if match[1] else match[0], text)
    path.write_text(text + "\n", encoding="utf-8")


def build(pack, library, base, name, legacy=None, skin=None):
    archive = pack / "__brarchive"
    animations = {key: value for document in documents(archive / "animations.brarchive")
                  for key, value in document.get("animations", {}).items()}
    controllers = {key: value for document in documents(archive / "animation_controllers.brarchive")
                   for key, value in document.get("animation_controllers", {}).items()}
    player = next(document["minecraft:client_entity"]["description"]
                  for document in documents(archive / "entity.brarchive")
                  if document.get("minecraft:client_entity", {}).get("description", {}).get("identifier") == "minecraft:player")
    aliases = player["animations"]
    destination = (library / "assets/models/player" / name).resolve()
    if destination.parent != (library / "assets/models/player").resolve():
        raise ValueError("Destination must be a single model folder")
    if destination.exists():
        raise FileExistsError("Refusing to overwrite an existing model: " + str(destination))
    base_files = list(base.glob("*.bbs.json"))
    if len(base_files) != 1:
        raise ValueError("Base model must contain exactly one BBS geometry file")
    model = json.loads(base_files[0].read_text(encoding="utf-8-sig"))
    config = json.loads((base / "config.json").read_text(encoding="utf-8-sig"))
    available = set(model["model"]["groups"])
    imported = {}
    audit = []
    for alias, identifier in aliases.items():
        if identifier not in animations:
            continue
        original = animations[identifier]
        converted, unmapped = convert(original, available)
        key = "as112/" + alias
        imported[key] = converted
        expressions = json.dumps(original)
        audit.append({"name": key, "source": identifier, "unmapped_bones": unmapped,
                      "mapped_bones": list(converted["groups"]),
                      "script_variables": sorted(set(re.findall(r"\b(?:v|variable)\.[a-zA-Z0-9_]+", expressions))),
                      "queries": sorted(set(re.findall(r"\b(?:q|query)\.[a-zA-Z0-9_]+", expressions))),
                      "runtime_metadata": [key for key in original if key not in ["bones", "animation_length", "loop"]]})
    legacy_names = []
    if legacy:
        legacy_files = list(legacy.glob("*.bbs.json"))
        if len(legacy_files) == 1:
            old = json.loads(legacy_files[0].read_text(encoding="utf-8-sig"))
            for key, value in old.get("animations", {}).items():
                imported["legacy/" + key] = value
                legacy_names.append(key)
    model["animations"] = imported
    config["procedural"] = False
    config["texture"] = "assets:models/player/" + name + "/steve.png"
    config.pop("animations", None)
    config.pop("sneaking_pose", None)
    config["actions"] = {}
    for alias, identifier in aliases.items():
        key = "as112/" + alias
        if key in imported:
            config["actions"][key] = {"name": key, "loop": animations[identifier].get("loop") is True,
                                      "smooth": True, "fade": 4, "fade_out": 4}
    for role in legacy_names:
        config["actions"][role] = {"name": "legacy/" + role, "fade": 4, "smooth": True}
    # Verified aliases/states in this pack: walk, run(move), crouch(snevrd), bob and attack.
    defaults = {"idle": "bob", "running": "walk", "sprinting": "move", "crouching": "snevrd",
                "crouching_idle": "qfzlng", "dying": "kuewhd",
                "swipe": "attack", "toot_horn": "tooting_goat_horn"}
    for role, alias in defaults.items():
        if "as112/" + alias in imported:
            config["actions"][role] = {"name": "as112/" + alias, "fade": 4, "fade_out": 4, "smooth": True}
            if role in ["crouching_idle", "dying"]:
                config["actions"][role]["loop"] = False
    for role in ["running", "sprinting", "crouching"]:
        if role in config["actions"]:
            config["actions"][role]["sync_group"] = "locomotion"
    # Item actions affect arms and their children while locomotion keeps the legs.
    for role in ["swipe", "consume", "drink", "shoot", "bow", "crossbow_charge", "crossbow_hold", "blocking", "toot_horn"]:
        if role in config["actions"]:
            config["actions"][role]["bones"] = "right_arm,left_arm"
    destination.mkdir(parents=True)
    write_json(destination / "model.bbs.json", model)
    write_json(destination / "config.json", config)
    shutil.copy2(skin or base / "steve.png", destination / "steve.png")
    source = destination / "source"
    source.mkdir()
    write_json(source / "player.json", player)
    write_json(source / "animations.json", {identifier: animations[identifier] for identifier in set(aliases.values()) if identifier in animations})
    write_json(source / "controllers.json", {identifier: controllers[identifier] for identifier in set(aliases.values()) if identifier in controllers})
    write_json(source / "manifest.json", json.loads((pack / "manifest.json").read_text(encoding="utf-8-sig")))
    report = {"pack": str(pack), "sha256": hashlib.sha256((archive / "animations.brarchive").read_bytes()).hexdigest(),
              "imported_player_aliases": len(audit), "unique_player_animations": len({entry["source"] for entry in audit}),
              "legacy_fallbacks": legacy_names, "default_mappings": defaults,
              "limitations": ["Bedrock controller scripts, events, anim_time_update and blend_weight are preserved but not executed by BBS.",
                              "Pack-specific script variables and unsupported queries require manual adaptation.",
                              "Only bones present on the supplied Steve rig are retargeted; accessory and first-person rigs may differ.",
                              "Discontinuous pre/post keyframes use a 0.00001 second boundary approximation."],
              "animations": audit}
    write_json(source / "import-report.json", report)
    return destination, report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("pack", type=Path)
    parser.add_argument("library", type=Path)
    parser.add_argument("--base", type=Path, required=True)
    parser.add_argument("--name", default="steve_as112_experimental")
    parser.add_argument("--legacy", type=Path)
    parser.add_argument("--skin", type=Path, help="Optional skin override for the supplied geometry")
    args = parser.parse_args()
    destination, report = build(args.pack, args.library, args.base, args.name, args.legacy, args.skin)
    print("Created", destination)
    print("Imported player aliases:", report["imported_player_aliases"])
    print("Legacy fallback animations:", len(report["legacy_fallbacks"]))
    print("Compatibility details:", destination / "source/import-report.json")


if __name__ == "__main__":
    main()
