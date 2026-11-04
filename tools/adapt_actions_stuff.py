"""Adapt a private, previously imported player model to BBS controller playback.

Pack content stays in the user's library or the explicitly selected validation directory.
Existing files receive a dated backup before an in-place installation.
"""
import argparse
from datetime import datetime
import json
import os
from pathlib import Path
import shutil

from import_actions_stuff import write_json


ROLES = {
    "idle": "bob", "running": "walk", "sprinting": "move", "crouching": "snevrd",
    "crouching_idle": "qfzlng", "dying": "kuewhd", "falling": "fall", "swipe": "attack",
    "jump": "jump", "jump_alt": "jump", "hurt": "hurt", "land": "legacy/land",
    "consume": "eat", "drink": "ygsrfx", "shoot": "rjnuku", "bow": "rjnuku",
    "crossbow_charge": "mhyyzj", "crossbow_hold": "hfnozn", "throw_spear": "mlndpo",
    "spyglass": "ofpzzq", "toot_horn": "tooting_goat_horn", "brush": "brush",
    "swimming": "swim", "swimming_idle": "swim", "crawling": "qgafwd",
    "flying": "fly", "flying_idle": "fly", "elytra": "ekwgfb", "riding": "legacy/riding_idle",
    "riding_idle": "legacy/riding_idle", "sleeping": "sleeping", "riptide": "bbs_riptide",
    "blocking": "oghagy", "base_pre": "", "base_post": "",
    "bundle": "holding", "spear_charge": "holding", "stab": "bbs_stab",
}
ONCE = {"dying", "swipe", "jump", "jump_alt", "hurt", "land", "stab"}
ARMS = {"swipe", "shoot", "consume", "drink", "bow", "crossbow_charge", "crossbow_hold",
        "throw_spear", "spyglass", "toot_horn", "brush", "blocking", "bundle", "spear_charge", "stab"}


def read(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def adapt(model_folder, output):
    source = model_folder / "source"
    player = read(source / "player.json")
    controllers = read(source / "controllers.json")
    native = read(source / "animations.json")
    model = read(model_folder / "model.bbs.json")
    config = read(model_folder / "config.json")
    animations = model["animations"]
    aliases = player["animations"]
    # These vanilla Bedrock resources are referenced but not shipped in the pack.
    animations["as112/sleeping"] = {"duration": 1, "groups": {
        "anchor_low": {"rotate": [[0, "linear", -90, 0, 0]]}}}
    animations["as112/look_at_target_ui"] = {"duration": 1, "groups": {
        "head": {"rotate": [[0, "linear", "query.head_pitch", "query.head_yaw", 0]]}}}
    animations["as112/tmxius"] = {"duration": 1, "groups": {
        "right_arm": {"rotate": [[0, "linear", -35, 0, -10]]},
        "left_arm": {"rotate": [[0, "linear", -35, 0, 10]]}}}
    animations["as112/bbs_riptide"] = {"duration": 1, "groups": {
        "anchor_low": {"rotate": [[0, "linear", -90, 0, "query.anim_time*720"]]}}}
    animations["as112/bbs_stab"] = {"duration": 0.4, "groups": {
        "right_arm": {"rotate": [[0, "linear", 0, 0, 0], [0.1, "linear", 85, -10, 0], [0.25, "linear", 70, -10, 0], [0.4, "linear", 0, 0, 0]],
                      "translate": [[0, "linear", 0, 0, 0], [0.1, "linear", 0, 0, -4], [0.4, "linear", 0, 0, 0]]}}}
    aliases["bbs_riptide"] = "bbs.riptide"
    aliases["bbs_stab"] = "bbs.stab"
    profile = {"format": 1, "aliases": aliases, "scripts": player["scripts"],
               "controllers": controllers, "clips": {}, "native_events": [], "direct_roles": ["bundle"],
               "pack_settings": {"oreville_ans:pntihm": "default", "oreville_ans:fyumxp": "default"}}
    for alias, identifier in aliases.items():
        name = "as112/" + alias
        if name not in animations:
            continue
        original = native.get(identifier, {})
        profile["clips"][alias] = {"name": name, "duration": animations[name]["duration"],
                                   "loop": original.get("loop") is True,
                                   "hold": original.get("loop") == "hold_on_last_frame" or not original,
                                   **{k: original[k] for k in ["anim_time_update", "blend_weight", "timeline"] if k in original}}
    profile["clips"]["bbs_riptide"]["loop"] = True
    profile["clips"]["bbs_riptide"]["hold"] = False
    profile["clips"]["bbs_stab"]["hold"] = False
    # Blink needs facial geometry absent from the ordinary Steve rig.
    profile["controllers"][aliases["blink"]] = {"initial_state": "default", "states": {"default": {}}}
    native_roots = profile["scripts"]["animate"]
    profile["scripts"]["animate"] = ["bbs.player.pose"]
    profile["controllers"]["bbs.player.pose"] = {"initial_state": "default", "states": {
        "default": {"animations": native_roots, "blend_transition": 0.2,
                    "transitions": [{"riptide": "q.is_using_riptide"}, {"creative": "q.is_creative_flying"}]},
        "creative": {"animations": ["fly", "look_at_target"], "blend_transition": 0.2,
                     "transitions": [{"riptide": "q.is_using_riptide"}, {"default": "!q.is_creative_flying"}]},
        "riptide": {"animations": ["bbs_riptide"], "blend_transition": 0.2,
                    "transitions": [{"default": "!q.is_using_riptide"}]}}}
    for role, alias in ROLES.items():
        name = alias if alias.startswith("legacy/") else "as112/" + alias
        if not alias:
            config["actions"][role] = {"name": ""}
            continue
        if name not in animations:
            raise ValueError(f"Missing animation for {role}: {alias}")
        action = {"name": name, "loop": role not in ONCE, "speed": 1, "fade": 4,
                  "fade_out": 4, "smooth": True, "interruptible": True, "priority": -1}
        if role in {"running", "sprinting", "crouching"}:
            action["sync_group"] = "locomotion"
        if role in ARMS:
            action["bones"] = "right_arm,left_arm"
        config["actions"][role] = action
    profile["native_events"] = [config["actions"][role]["name"] for role in ["swipe", "jump", "jump_alt"]]
    profile["role_defaults"] = {role: config["actions"][role] for role in ROLES}
    config["controller"] = "controllers.bbs.json"
    report = {"controller_count": len(profile["controllers"]),
              "state_count": sum(len(c["states"]) for c in profile["controllers"].values()),
              "clip_aliases": len(profile["clips"]), "bbs_roles": ROLES,
              "vanilla_adaptations": ["sleeping", "look_at_target_ui", "tmxius"],
              "bbs_fallbacks": {"land": "legacy/land", "riding": "legacy/riding_idle", "riding_idle": "legacy/riding_idle",
                                "bundle": "holding pose through the BBS item action pipeline", "spear_charge": "holding pose for direct previews; native controller during play",
                                "stab": "BBS arm thrust for the version-specific stabbing event",
                                "riptide": "BBS spin pose for a state without a directly named source clip"},
              "omitted": ["blink: normal Steve has no facial bones", "sound effects", "particle effects"],
              "query_approximations": ["Recorded actors without health channels use 20 health while alive.",
                                       "Camera distance and cape queries use neutral third-person defaults.",
                                       "The gliding speed factor uses the Java player's velocity coefficient.",
                                       "Uninitialized variables in legacy fallback clips keep their original zero default.",
                                       "Bedrock pack settings use the normal Steve preset; unused custom settings are enabled.",
                                       "Kinetic spear cooldowns and fishing-rod animation frame are unavailable in this game version.",
                                       "Accessory and first-person bones absent from the original rig are not fabricated."]}
    output.mkdir(parents=True, exist_ok=True)
    if output.resolve() == model_folder.resolve():
        backup = model_folder / "source" / ("before-controllers-" + datetime.now().strftime("%Y%m%d-%H%M%S-%f"))
        backup.mkdir()
        for name in ["model.bbs.json", "config.json", "controllers.bbs.json", "controller-adaptation-report.json"]:
            if (model_folder / name).exists():
                shutil.copy2(model_folder / name, backup / name)
    # Publish the opt-in config last, after all referenced resources are complete.
    for name, value in [("controllers.bbs.json", profile), ("model.bbs.json", model),
                        ("controller-adaptation-report.json", report), ("config.json", config)]:
        temporary = output / (name + ".bbs-controller.tmp")
        write_json(temporary, value)
        os.replace(temporary, output / name)
    return report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("model", type=Path)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    report = adapt(args.model, args.output or args.model)
    print(json.dumps({k: report[k] for k in ["controller_count", "state_count", "clip_aliases"]}))


if __name__ == "__main__":
    main()
