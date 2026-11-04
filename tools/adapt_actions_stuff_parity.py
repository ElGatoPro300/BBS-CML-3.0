"""Stage a private player preset with ordered Molang channels and attachment controllers.

This command never overwrites a model. Source pack assets remain in the selected private output.
"""
import argparse
from collections import Counter
import json
from pathlib import Path
import re
import shutil

from import_actions_stuff import adapt_expression, channel, convert, documents, write_json


KNOWN = {"bob": "idle/breathe", "walk": "locomotion/walk", "move": "locomotion/run",
         "snevrd": "locomotion/crouch_walk", "qfzlng": "locomotion/crouch_idle",
         "rjnuku": "bow/aim", "mhyyzj": "crossbow/aim", "hfnozn": "crossbow/charge",
         "oghagy": "shield/block", "holding": "items/hold", "eat": "items/eat",
         "ygsrfx": "items/drink", "attack": "combat/attack", "jump": "locomotion/jump",
         "hurt": "combat/hurt", "fall": "locomotion/fall", "fly": "locomotion/fly",
         "swim": "locomotion/swim", "kuewhd": "combat/death", "ekwgfb": "locomotion/glide",
         "mlndpo": "trident/throw", "ofpzzq": "items/spyglass", "qgafwd": "locomotion/crawl"}


def read(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def category(animation):
    bones = animation.get("groups", {})
    if not bones:
        return "logic/events"
    if any("leg" in key for key in bones):
        return "locomotion/pose"
    if any("arm" in key for key in bones):
        return "upper_body/pose"
    if "head" in bones:
        return "head/pose"
    return "body/pose"


def action_hints(profile):
    terms = {"crossbow": "crossbow", "bow": "bow", "shield": "shield", "trident": "trident",
             "spyglass": "spyglass", "goat_horn": "horn", "brush": "brush", "fishing_rod": "fishing",
             "is_swimming": "swim", "is_gliding": "glide", "is_sleeping": "sleep", "is_riding": "riding",
             "is_sneaking": "crouch", "is_sprinting": "run"}
    variables = {}

    def tags(text):
        result = {category for word, category in terms.items() if re.search(r"\b" + word + r"\b", text)}
        for variable in re.findall(r"\b(?:v|variable)\.[a-z0-9_]+", text):
            result.update(variables.get(variable.split(".", 1)[1], set()))
        return result

    scripts = json.dumps(profile["scripts"])
    for _ in range(3):
        for name, expression in re.findall(r"\b(?:v|variable)\.([a-z0-9_]+)\s*=([^;]+);", scripts):
            values = tags(expression)
            if len(values) == 1:
                variables[name] = values
    hints = {}
    for controller in profile["controllers"].values():
        controller_tags = tags(json.dumps(controller))
        incoming = {}
        for state in controller["states"].values():
            for transition in state.get("transitions", []):
                for target, expression in transition.items():
                    incoming.setdefault(target, set()).update(tags(expression))
        for name, state in controller["states"].items():
            values = incoming.get(name, set()) or controller_tags
            if len(values) != 1:
                continue
            for layer in state.get("animations", []):
                for alias in [layer] if isinstance(layer, str) else layer:
                    clip = profile["clips"].get(alias)
                    if clip:
                        hints.setdefault(clip["name"], set()).update(values)
    return {name: next(iter(values)) for name, values in hints.items() if len(values) == 1}


def naming(model, hints):
    mapping = {}
    counters = Counter()
    for old, animation in sorted(model["animations"].items()):
        alias = old.removeprefix("as112/")
        if old.startswith("legacy/"):
            new = "legacy/" + re.sub(r"[^a-z0-9_/]+", "_", alias.removeprefix("legacy/").lower())
        elif alias in KNOWN:
            new = "as112/" + KNOWN[alias]
        elif not re.fullmatch(r"[a-z]{6}", alias):
            new = "as112/" + re.sub(r"[^a-z0-9_/]+", "_", alias.lower())
        else:
            group = hints[old] + "/pose" if old in hints else category(animation)
            counters[group] += 1
            new = "as112/" + group + "_" + str(counters[group]).zfill(3)
        if new in mapping.values():
            raise ValueError("Duplicate descriptive animation name: " + new)
        mapping[old] = new
    return mapping


def rename_layers(values, aliases):
    return [aliases.get(value, value) if isinstance(value, str)
            else {aliases.get(key, key): expression for key, expression in value.items()} for value in values]


def rename_profile(profile, mapping):
    aliases = {key: mapping[clip["name"]].removeprefix("as112/") for key, clip in profile["clips"].items()}
    controllers = {}
    for index, (old, controller) in enumerate(profile["controllers"].items(), 1):
        layers = [key for state in controller["states"].values() for value in state.get("animations", [])
                  for key in ([value] if isinstance(value, str) else value)]
        groups = Counter(aliases[key].split("/")[0] for key in layers if key in aliases)
        group = groups.most_common(1)[0][0] if groups else "state"
        controllers[old] = "controller.player." + group + "." + str(index).zfill(3)
    for key, identifier in profile["aliases"].items():
        if identifier in controllers:
            aliases[key] = controllers[identifier].removeprefix("controller.")
    profile["aliases"] = {aliases.get(key, key): controllers.get(value, value) for key, value in profile["aliases"].items()}
    aliases.update(controllers)
    profile["scripts"]["animate"] = rename_layers(profile["scripts"]["animate"], aliases)
    profile["clips"] = {aliases.get(key, key): {**value, "name": mapping[value["name"]]}
                        for key, value in profile["clips"].items()}
    updated = {}
    for old, controller in profile["controllers"].items():
        states = controller["states"]
        names = {name: "phase_" + str(i).zfill(2) if re.fullmatch(r"[a-z]{6}", name) else name
                 for i, name in enumerate(states, 1)}
        for state in states.values():
            state["animations"] = rename_layers(state.get("animations", []), aliases)
            state["transitions"] = [{names[key]: expression for key, expression in transition.items()}
                                    for transition in state.get("transitions", [])]
        controller["states"] = {names[key]: state for key, state in states.items()}
        controller["initial_state"] = names[controller.get("initial_state", "default")]
        updated[controllers[old]] = controller
    profile["controllers"] = updated
    profile["native_events"] = [mapping.get(name, name) for name in profile["native_events"]]
    for config in profile["role_defaults"].values():
        config["name"] = mapping.get(config["name"], config["name"])
    return controllers


def attachment(description, geometries, animations, controllers, settings):
    aliases = description["animations"]
    native = {identifier: animations[identifier] for identifier in aliases.values() if identifier in animations}
    identifier = description["identifier"]
    geometry = geometries.get(description["geometry"]["default"], {"bones": [{"name": "shield", "pivot": [0, 0, 0]}]})
    groups = {bone["name"]: {"origin": bone.get("pivot", [0, 0, 0]),
                             **({"parent": bone["parent"]} if "parent" in bone else {})}
              for bone in geometry["bones"]}
    for animation in native.values():
        for name in animation.get("bones", {}):
            groups.setdefault(name, {"origin": [0, 0, 0]})
    converted = {}
    clips = {}
    for alias, source in aliases.items():
        if source not in native:
            continue
        animation = native[source]
        parts = {}
        for bone, transform in animation.get("bones", {}).items():
            parts[bone] = {}
            for key, target in [("position", "translate"), ("rotation", "rotate"), ("scale", "scale")]:
                if key not in transform:
                    continue
                frames = channel(transform[key])
                for frame in frames:
                    frame[2:] = [adapt_expression(value) for value in frame[2:]]
                parts[bone][target] = frames
            if "relative_to" in transform:
                parts[bone]["relative_to"] = transform["relative_to"]
        duration = max(animation.get("animation_length", 1), 0.05)
        converted[alias] = {"duration": duration, "groups": parts}
        clips[alias] = {"name": alias, "duration": duration, "loop": animation.get("loop") is True,
                       "hold": animation.get("loop") == "hold_on_last_frame",
                       **{key: animation[key] for key in ["anim_time_update", "blend_weight", "timeline", "start_delay"] if key in animation}}
    mount = "shield" if identifier == "minecraft:shield" else "item"
    reference = {"main_hand": {"position": [0, 0, 0], "rotation": [0, 0, 0], "scale": 1},
                 "off_hand": {"position": [0, 0, 0], "rotation": [0, 0, 0], "scale": 1}}
    if identifier == "minecraft:bow":
        for hand, x in [("main_hand", 1.5), ("off_hand", -1.5)]:
            reference[hand] = {"position": [x, 1, -1], "rotation": [0, 0, 0], "scale": 0.9}
    elif identifier == "minecraft:crossbow":
        for hand in reference:
            reference[hand] = {"position": [0, 23.5, -6], "rotation": [90, 0, 0], "scale": 1}
    else:
        for hand, z in [("main_hand", 90), ("off_hand", -90)]:
            reference[hand] = {"position": [-1, 9, 9], "rotation": [90, 0, z], "scale": 1}
    return {"mount": mount, "grip_reference": reference, "source_geometry": geometry,
            "model": {"groups": groups}, "animations": converted,
            "controller": {"format": 1, "aliases": aliases, "scripts": description["scripts"],
                           "clips": clips, "pack_settings": settings,
                           "controllers": {key: controllers[key] for key in aliases.values() if key in controllers}}}


def stage(model_folder, pack, output):
    if output.exists():
        raise FileExistsError(output)
    model = read(model_folder / "model.bbs.json")
    if model.get("animation_aliases"):
        raise ValueError("Use a pre-parity backup as input; this preset is already migrated")
    config = read(model_folder / "config.json")
    profile = read(model_folder / "controllers.bbs.json")
    player = read(model_folder / "source/player.json")
    native = read(model_folder / "source/animations.json")
    for alias, identifier in player["animations"].items():
        if identifier in native:
            model["animations"]["as112/" + alias], _ = convert(native[identifier], set(model["model"]["groups"]))
    mapping = naming(model, action_hints(profile))
    model["animations"] = {mapping[key]: value for key, value in model["animations"].items()}
    model["animation_aliases"] = mapping
    config["actions"] = {mapping.get(key, key): {**value, "name": mapping.get(value["name"], value["name"])}
                         for key, value in config["actions"].items()}
    controller_names = rename_profile(profile, mapping)
    archive = pack / "__brarchive"
    all_animations = {key: value for document in documents(archive / "animations.brarchive") for key, value in document.get("animations", {}).items()}
    all_controllers = {key: value for document in documents(archive / "animation_controllers.brarchive") for key, value in document.get("animation_controllers", {}).items()}
    geometries = {geometry["description"]["identifier"]: geometry for document in documents(archive / "models/entity.brarchive") for geometry in document.get("minecraft:geometry", [])}
    settings = {**profile["pack_settings"], "oreville_ans:jlfjfs": True, "oreville_ans:ksgtzn": True}
    profile["attachments"] = {}
    for document in documents(archive / "attachables.brarchive"):
        description = document.get("minecraft:attachable", {}).get("description", {})
        if description.get("identifier") in {"minecraft:bow", "minecraft:crossbow", "minecraft:shield"}:
            profile["attachments"][description["identifier"]] = attachment(description, geometries, all_animations, all_controllers, settings)
    output.mkdir(parents=True)
    for name, value in [("model.bbs.json", model), ("config.json", config), ("controllers.bbs.json", profile)]:
        write_json(output / name, value)
    for skin in model_folder.glob("*.png"):
        shutil.copy2(skin, output / skin.name)
    report = {"animation_names": mapping, "controller_names": controller_names,
              "attachments": list(profile["attachments"]), "known_action_names": KNOWN,
              "limitations": ["Unidentified clips receive bone/function categories and stable numbered pose names, not guessed action labels.",
                              "Attachment controllers animate Java item meshes relative to imported neutral grips; custom Bedrock item mesh/material selection is not rendered.",
                              "Sound and particle events are retained in the source, not emitted by the controller runtime."]}
    write_json(output / "parity-adaptation-report.json", report)
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("model", type=Path)
    parser.add_argument("pack", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    result = stage(args.model, args.pack, args.output)
    print(json.dumps({"animations": len(result["animation_names"]), "attachments": result["attachments"]}))
