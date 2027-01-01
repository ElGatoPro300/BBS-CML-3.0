# Replay groups — blueprint (RG0)

Status: **blueprint signed off: all six questions decided (section 8). No code written yet; the next step is RG1.** Behaviour comes from
BBS CML Edition 2.2 (`Replays`, `UIReplayList`, `UIReplaysEditor`, `BaseFilmController`), used as a
specification only; nothing is copied. Part of the mob capture work
([mob-capture-blueprint.md](mob-capture-blueprint.md), section 9), but useful on its own.

---

## 1. Problem statement

A film can have dozens of replays (the mob capture alone can add one per entity). 2.2 lets the
user put them in **groups**: folders that can be nested, that behave as a replay of their own
(they have a timeline), and whose tracks act on every member. The developer asks for the same in
3.0 with two rules:

1. The tracks of a group have **the same colors and the same behaviour as the tracks of the
   forms**.
2. A group can hold forms of different types, so it only shows **the tracks that are common to
   all of its forms**.

## 2. What 2.2 does

### 2.1 Data

- A group is a `Replay` with `is_group = true` and a `uuid`, and no form. A member holds
  `group = "<uuid>/<uuid>/…"`: **the path of the groups it is in**, outermost first. A group is
  nested by having a `group` path itself. `Replays` also migrates a very old form of data where
  `group` was a plain name (it creates the group replays and keeps the members next to each
  other).
- Members are kept contiguous after their group in the list; the list builds the tree from the
  order of the replays plus the paths.

### 2.2 List and actions (`UIReplayList`, about 2600 lines in 2.2)

Group rows with collapse and expand (the state is remembered by path), create a group, rename,
move replays and groups in and out by drag, *leave group*, *ungroup* (the members go up one
level), *delete group* (children are re-parented), duplicate, copy and paste a group with its
members (new uuids, remapped paths), selecting a group, a count of members.

### 2.3 Tracks

A selected group shows a **fixed list** of tracks over a dummy form: `visible`, `render`,
`transform`, `transform_overlay`, `illusion`, `color` (with `color_grade`, `paint`, `glow` nested
under it) plus the shadow size and opacity channels. The list is fixed because a group "can
contain any form type".

### 2.4 How a group acts on its members (`BaseFilmController`)

At render time, for each ancestor group of a replay, outermost first:

- the group's `enabled` and its visibility at the group's own time gate the member;
- `color` is multiplied;
- `transform` is applied as a parent matrix (translate, pivot, rotate, scale) before the member's;
- paint, glow, color grade and illusion are passed down as group values;
- the shadow size and opacity are merged onto the member.

The orbit camera also orbits around a group (the pivot is the first member).

## 3. What 3.0 has

- **Category folders**, single level: `Replay.category` (no `/`), a folder row in the list
  (`ReplayListEntry.Kind.FOLDER`), a color per category (`film.replayCategoryColors`),
  collapse, drop onto a folder, create and remove, "move to category". A folder is **not** a
  replay: it has no tracks and no data of its own.
- `Replay.uid`: a stable identity other parts of the film use to refer to a replay (created when
  needed with `ensureUid()`), which is the natural id of a group.
- `ReplayMigrator` (2.2 → 3.0) turns the old `group` string into `category`. It does not know
  `is_group` nor the uuid paths, so a 2.2 film with groups arrives with empty replays and
  garbage in `category`.
- The replay list is already split (`UIReplayList` 905 lines, `ReplayListActions`,
  `ReplayCategoryController`, `ReplayListRenderer`, `ReplayChannelSheetBuilder`).
- Track sheets of a replay are built by `ReplayChannelSheetBuilder`, the properties of a form
  are applied by `FilmModifierPlayback.applyProperties` inside `BaseFilmController.renderEntity`.
- Edits go through `BaseValue.edit` (one action, one undo step).

Missing: the group replay, nesting, the group timeline, the application of a group to its
members, copy / duplicate of a group, and the import of 2.2 groups.

## 4. Proposed design

### 4.1 Data

`Replay` gets `is_group` and `group` with the **same names and meaning as 2.2** (so the
converter and old data match): `group` is the path of group ids joined by `/`. The id of a group
is its `uid` (`ensureUid()`), instead of a second `uuid` field. A group has no form; its
`properties` hold its tracks. Saved only when set, so existing films do not change.

### 4.2 Domain (pure Java, package `mchorse.bbs_mod.film.groups`)

- `GroupPaths`: path operations as plain strings (parent, depth, is-descendant, re-parent a
  subtree, remap ids for a copy).
- `GroupTree`: from the replays (as plain id, path and group flag records) builds the ordered
  tree the list shows and the members of each group (recursive).
- `GroupTrackSet.common(...)`: the property ids (with their type) that **every** member form has,
  recursively through nested groups. Pure over plain "property description" records, so it is
  checkable without the game.
- `GroupCombine`: the rule that merges a group value into the member value, one rule per kind
  of property (section 4.5).
- A plain-Java check in `tools/` for all of them.

### 4.3 List (adapter, client)

Groups as rows next to the category folders, with indentation by depth, the same actions as 2.2
(create, rename, leave, ungroup, delete with re-parenting, drag in and out, count, collapse
remembered per path) and copy, duplicate and paste of a group. Built from `GroupTree`, reusing
`ReplayListEntry`, `ReplayListRenderer` and `ReplayListActions`; every change is one
`BaseValue.edit`.

### 4.4 Tracks

A selected group shows its timeline through the same `ReplayChannelSheetBuilder` as a replay,
over the **common** property set of its members (4.2). Colors, titles, editors, interpolation and
keyframe shapes come from the form property itself, so they are the same as in a form. A group
with no forms below it shows the properties every form has. Keyframes of a track that stops
being common are **kept and hidden**, and come back if the set grows again.

### 4.5 Application at render

A new step in the film controller walks the ancestor groups of a replay and combines their
values into the member before its own properties are applied. One rule per kind: visibility and
`enabled` are AND-ed, color is multiplied, transform is the parent of the member's, any other
property **overrides** the member's value while the group track has keyframes (proposal, see
question 2). Same code path as the form properties (`FilmModifierPlayback`), not a copy.

### 4.6 Converter and capture

- RG-import: `ReplayMigrator` keeps 2.2 groups as groups (`is_group`, uuid → `uid`, the
  `group` path remapped) and still turns the very old name-style `group` into groups the way
  `Replays` does in 2.2; today it turns it into `category`.
- The mob capture puts the replays of one entity type into one group (the bulk capture at the
  start; an interaction capture joins the group of its type when the take has one).

## 5. Phases

One phase per request, each ends compiling with the roadmap updated.

| Phase | Scope | Difficulty and reasoning |
|-------|-------|--------------------------|
| **RG0** | This blueprint and the answers of section 8 | **High** · reasoning high. Design, no code. |
| **RG1** ✅ | Data (`is_group`, `group`), the pure `GroupPaths` and `GroupTree`, the plain-Java check (**Done**: `Replay.isGroup` and `Replay.group`, written only when they are not the default, so no saved film changes; `GroupPaths`, `GroupTree` (with `flatten` for collapsed groups, descendants, member count, and strays shown at the root) and `ReplayGroups.tree` in `mchorse.bbs_mod.film.groups`; `tools/check_group_tree.py`) | **Medium** · reasoning medium. Port of the 2.2 data model; the tree is pure and small. |
| **RG2** ✅ | The list: group rows, nesting, collapse, create, rename, leave, ungroup, delete, drag in and out | (**Done, in-game check pending**: group rows in the list (`ReplayListEntry.Kind.GROUP`, built from `GroupTree`, collapse by path, a folder icon, the member count and the chevron), `ReplayGroupController` (add a group around the selected replays or an empty one, rename, ungroup, delete with everything inside, leave group, drop a replay on a group row), the context menu entries and the strings in the 22 languages. **List order, settled:** the category folders hold the top level of the tree (a top-level replay or group goes under its own category); the content of a group stays under the group whatever the category of its members, so a category is only a label inside a group; dropping a replay on a category folder takes it out of its group. Not yet: opening a group in the replay editor (its timeline is RG4), the effect of a group on its members (RG3), copy / duplicate / paste of a group (RG5); group rows also appear in the other replay pickers) | **High** · reasoning medium-high. Port of a large 2.2 list into the 3.0 collaborators (`ReplayListActions`, `ReplayCategoryController`), long but mechanical. |
| **RG3** ✅ | Application of the groups at render and in the editor preview (`GroupCombine`) | (**Done, in-game check pending**: `GroupCombine` (pure rules, in the check) and `GroupApplication` (client): the groups a replay is in, outermost first, act on it when it is drawn. A group whose `enabled` is off, or whose `visible` / `render` track is off, hides the members (`FilmEntityRenderer`); the `transform` and `transform_overlay` tracks of every group are applied as the parent of the form, after the replay matrix and before the form; any other track the group has keyframes in is put on the member's form after its own tracks (`FilmModifierPlayback.applyProperties`): a color is multiplied, anything else replaces the value; a group with no keyframes changes nothing. The time of a group is the time of the member, looped by the group. Not done: the shadow of the group, the orbit camera around a group (it needs a group to be selectable, so it goes with RG4), and the group tracks cannot be created by hand until RG4) | **High** · reasoning high. Port of the 2.2 maths, but over the 3.0 render path and with a generic rule for any property. |
| **RG4** ✅ | The group timeline: `GroupTrackSet.common`, sheets with the form colors, hidden data kept | (**Done, in-game check pending**: `GroupTrackSet.common` (pure, in the check) and `GroupSheets`: a click on a group row (not on its chevron) opens it in the replay editor, and its timeline shows the properties every form inside it has, at any depth, with the same color and icon per property as the tracks of a form; the sheets are made over a copy of a form of the group, never a live form. A group with no forms shows what Billboard, Model and Mob forms share. Only the properties of the form itself are offered (the ones of its parts and its poses change with the model). The channels of a property that stops being common stay in the group, hidden, and still act on the members that have the property. The orbit camera circles the first replay of an open group (`UIFilmController.getOrbitEntity`). Limit: the group time is the time of the member, so a group that loops on its own shows its tracks on the film tick) | **High** · reasoning high. **New in 3.0** (the 2.2 list was fixed); the part most likely to hide bugs. |
| **RG5** ✅ | Copy, duplicate and paste of a group; converter and import of 2.2 groups; strings in the 22 languages | (**Done, in-game check pending**: copy, duplicate and paste of a group with everything inside it (`ReplayGroupController`, clipboard key `_CopyGroup`; every copied group gets a new id, the paths follow, and a path that goes through a group the film does not have becomes the root; the entries are in the menu of the group row and Paste group in any menu when the clipboard has one). The converter: `ReplayGroupMigrator` keeps the group paths of a 2.2 film, turns the `uuid` of every replay into its `uid`, turns an old plain folder name in `group` into the category of the replay and drops a path to a group that does not exist (`tools/check_group_migration.py`); `ReplayMigrator` no longer turns every `group` into a category. Limits: the paint, glow, color grade and illusion tracks of a 2.2 group are not carried (3.0 moved them to modifiers and groups have none), and the list order of a duplicate is the end of the list) | **Medium** · reasoning medium. Port of 2.2 behaviour. |
| **RG6** ✅ | Mob capture into groups (hook of MC3 and the bulk capture of MC5) | (**Done for what exists, in-game check pending**: `MobCaptureRecorder.openTypeGroup(film, typeId, label)` opens the group of an entity type in the take, and every mob captured from then on of that type joins it (otherwise it stays a plain replay with the type in its category). The take clears its groups when it ends. What opens the groups at the start is the bulk capture of MC5, which does not exist yet; an interaction capture alone never creates a group) | **Medium** · reasoning medium. |

(The mob capture blueprint called these RG0–RG4; the work is split in more steps here.)

## 6. Risks and trade-offs

- **Two folder systems.** Categories and groups are both folders in the same list (decision of
  section 8.1). The list must make clear which is which, and a later step may merge them.
- **One rule for any property** is the weak point: a property that is neither a number to
  multiply nor a switch has no obvious way to combine, hence the *override* default.
- **Not testable without the game** apart from the pure classes; the developer checks the list
  and the render in game phase by phase.
- **Collab and undo.** Groups change several replays at once (drag, delete with re-parenting); each
  action is one `BaseValue.edit` so it is one undo step and one collab update.
- **Alternative considered:** growing the existing category folders into groups. It keeps one
  system but changes saved films (a category is a plain string today) and the color-per-category
  feature; see question 1.

## 7. Relationship to BBS CML 2.2

2.2 is the functional specification only. Behaviour to match: the data names, the nesting by
path, the list actions, and the way a group acts on its members. Not copied: `UIReplayList`
(2600 lines), the fixed track list and the monolithic render code in `BaseFilmController`.

## 8. Decisions and questions

### 8.1 Decided

1. **Groups and categories live together (option A), for now.** Categories stay as they are:
   single-level folders with a color and no tracks. Groups are a new kind of row. Nothing that
   exists changes, and no saved film changes unless it uses groups. What follows from it:
   - A **replay** has both fields independently: `category` (a label folder) and `group` (the
     path of groups). It can be in a category and in a group at the same time.
   - A **group** is itself a replay, so it can also carry a `category`. Its members do not
     inherit it.
   - The list shows a group as a row of its own look (a tracks icon and the member count),
     different from the category folder, so the two cannot be mistaken.
   - **Order in the list** (to settle in RG2 with a mock-up, the data is the same either way):
     the members stay under their group and the category is only a label, or the list is built
     per category first as today and the group rows nest inside each category.
   - A later step may merge categories into groups (the former option B): a migration on load
     where a category becomes a group without tracks and its color moves to the group. It is
     **not** part of RG1–RG6.

2. **Properties without an obvious combination.** Visibility and `enabled` are AND-ed, color is
   multiplied, transform is the parent of the member's, and **any other property overrides the
   member's value while the group track has keyframes**; an empty group track changes nothing.
3. **A group with no forms** shows the properties that every form has (visible, transform,
   color…).
4. **Orbit camera:** the orbit around a group (pivot = first member) is ported with RG3.
5. **Copy, duplicate and paste of a group** with its members are included (RG5): new ids and the
   group paths remapped.
6. **Id of a group:** `uid` is reused instead of a new `uuid` field; the converter maps the 2.2
   `uuid` to `uid`.

### 8.2 Left to each phase

The mock-up of the list order (8.1) in RG2, and the exact property list of the common track set
in RG4, which comes from the forms themselves; neither is a design question.

## 9. The copies of an actor in a group (2027-01-01)

The copies of a Trail or an Array were drawn where the actor would be without its groups. Now:

- **Where a copy is** (`CopyGroups`): where the groups had the actor at the moment of the copy. One that goes with the actor goes with its groups as they are now, and one that only goes with its position keeps the turn
  they gave it then. The groups are not held by a Step, as for the actor. A frozen copy of a body that a Step holds reads them at its own time, or it would shake.
- **What they put on the form**: the other tracks of a group (a color, for one) are read at the moment of the copy, and a copy of a moment the group hid the actor is not drawn.
- **What the separation is measured on** (`TrailFilmAxes`, `TrailCopyPath`): the way of the actor counts what its groups move, so one that stands still in a group that moves leaves copies that are set apart by distance.
- **Edits of a group**: they measure that way again, and the motion that Smear Frames and Motion Lines remember. Moving the replay to another group does too.
- **The offset object of an Array** (`FilmObjectOffsets`): measured between where both replays are drawn, with the groups of each one.

Left as it is for the actor: the round shadow and the light are taken from where it would be without its groups, and so are the ones of its copies.
