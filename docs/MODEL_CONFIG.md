# Model `config.json`

Each model folder can have a `config.json`. The models that ship with the mod have one (the player models, for example, list their `disabledBones`), and a folder of the game (`config/bbs/assets/models/...`) can have its own.

## Which config is read

By default the config that wins is the **whole** config: the one in the folder of the game replaces the one of the mod, and the keys it does not write fall back to the defaults of the model, **not** to the ones of the mod. A folder config that only says `{"culling": false}` loses `texture`, `pose_group`, `disabledBones` and the rest of what the mod wrote.

## `inherit_base`

A config that sets `"inherit_base": true` keeps the keys it does not write from the config below it (the one of the mod, or the next layer):

```json
{
    "inherit_base": true,
    "culling": true
}
```

- Without the key, or with `false`, nothing changes: the config that wins is read as it is.
- A key the config writes replaces the key of the base **whole**. A list or a map is not mixed with the one of the base, so `"disabledBones": []` clears the list the base had, and a map such as `armor_slots` has to be written complete.
- Each config decides for itself whether it inherits from the next one, so layers can be chained.
- A key of the base cannot be removed, only replaced by another value (an empty one, for a list).

## The model editor

The editor of the models shows the values of the whole (the base with the config over it), and when it saves it writes **only what was edited** over the config of the folder, so what is inherited stays out of the file. The tab General has a toggle, "Inherit the base config", that writes `inherit_base`. Turn it on for a model that has no config of its own in the folder and the editor saves the whole config it shows plus the flag, so it is better to start from a config that only has the keys you want to change.

## Notes

- The flag is read from the config that wins, so it has no effect in the config that ships with the mod.
- It applies to the config of a model (`models/<id>/config.json`) only.

## `procedural_leg_nudge`

For a model with `"procedural": true`. Vanilla gives the legs of a standing player a yaw and a roll of 0.005 rad, which on the rig of a model shows as the legs a little apart. The procedural animation leaves that out by default. `"procedural_leg_nudge": true` keeps it, as it was before. The General tab of the model editor has a toggle for it ("Leg micro-spread"), that is only enabled with the procedural animation.

## `ik_bones`

For a cubic model whose bones bend (`bends`). `"ik_bones": true` gives each limb with an elbow or a knee the bones an IK chain needs and it does not have: `<limb>_end`, `controller_<limb>` and `pole_<limb>`. They are made when the model loads; the file of the model does not change. The section of the bends of the model editor has a toggle for it ("Create IK bones").
