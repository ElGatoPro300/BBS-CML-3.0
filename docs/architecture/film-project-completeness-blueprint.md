# Film project completeness — blueprint (FP series)

> **Status:** **FP0 to FP7 written (2026-12-26), not checked in game.** `check_film_project.py` covers every reference of an asset in both import modes. The structures of the world (FP5) and the notice (FP6) need the client: they compile, nobody has seen them work. Sections 1 and 2 describe the state before the change.

## 1. Problem

A `.bbsproject` should carry every file its film needs. Today it does not, and only one of the gaps is noticed by the user (as a generic error).

| Reference in the film | Export today | Safe import today |
|---|---|---|
| `structure: "assets:house"` | **Fails**: `Missing project asset: house` (the file is `structures/house.nbt`) | Not rewritten |
| `structure: "minecraft:my_house"`, saved in the `generated` folder of the world | Left out, silent | Stays pointing at a world the other user does not have |
| `font: "Comic"` (label form, subtitle clip), fixed or in keyframes | Left out, silent | Not rewritten |
| `model` changed by keyframes (`properties` of a replay, hand tracks of the POV) | Left out, silent | Not rewritten |
| `_n.png`, `_s.png` and `.mcmeta` next to a texture outside a model folder | Left out, silent | Nothing to rewrite: they only need to stay next to the texture |

Already correct: base model folders, particles, audio, textures (fixed, in keyframes and layered), dependencies inside JSON assets, rollback.

Out of scope: installing the baked world in BBS, presets and settings, and addon files. See also section 6.

## 2. Causes

1. **References are recognized by the name of their own key.** A keyframe is saved as `{"tick": 0, "value": "hero"}`, so the key is `value` and the `model` above it is lost. The HUD properties do the same: `"font": {"value": "Comic", "font": {"keyframes": [...]}}`.
2. **`structure_file` is the 2.2 name.** The form of 3.0 saves `structure`, with its own meaning of `assets:` (relative to `structures/`, `.nbt` omitted).
3. **The rules are written twice**, in `ProjectDependencies.scan` and in `ProjectReferences.reference`. Any fix made in one alone gives a file that travels but is not found.

## 3. Approach

One walker knows what each string *is*; collecting and rewriting are two uses of it.

### Role of a string

- The key is the last segment of its path (`0/1/model` is `model`).
- `value` and `keyframes` inherit the role of what contains them. Nothing else does.
- Roles: `ASSET` (`assets:` links), `MODEL`, `PARTICLE`, `STRUCTURE`, `FONT`, `RELATIVE` (inside JSON assets only).
- `STRUCTURE` and `FONT` apply only to the film document, never inside asset JSON, where those words can mean something else.
- `STRUCTURE` is tested before `ASSET`, because both start with `assets:`.

### Classes

| Class | Side | Change |
|---|---|---|
| `film/project/ProjectReferenceWalker` (new) | Domain | Walks a document and gives each string with its role to a function that returns the string to keep. The only place with the rules |
| `film/project/ProjectReferenceFiles` (new) | Domain | From role and value to asset path, and back: `assets:house` and `structures/house.nbt`, `Comic` and `fonts/Comic.ttf` or `.otf` |
| `ProjectDependencies` | Domain | Uses both; adds the companions of a `.png`; keeps the list of missing files |
| `ProjectReferences` | Domain | Uses both; its own rules go away |
| `ProjectPaths.imported` | Domain | Fonts stay flat: `fonts/<namespace>_Comic.ttf` |
| `FilmProjectArchive.write` | Domain | Returns the missing files |
| `utils/resources/StructureIds` (new) | Domain | The rules of the structure ids, taken out of `StructureManager` so that both share them |
| `StructureManager` | Client | Extracts from `load` the lookup of a structure file of the world, so that export and render agree |
| `ui/film/project/WorldStructureAssets` (new) | Client | Wraps `ProviderProjectAssets` and serves the structures of the world as `structures/world/<namespace>/<path>` |
| `FilmProjectActions` | Client | Points the exported snapshot (never the open film) at those structures, and names the missing files |

Public API:

```java
/** Walks the document in place; the function returns the string to keep. */
static void walk(BaseType data, boolean film, Visitor visitor) throws IOException;

interface Visitor { String visit(ReferenceRole role, String value) throws IOException; }

/** @return the files of the film that were not found, empty when the project is complete */
static List<String> write(Path destination, MapType film, ProjectAssetSource assets, String name, WorldBundle world) throws IOException;
```

### Decisions already taken by the code

- **Fonts must be flat.** `BBSFontManager` lists `assets/fonts` without subfolders, so the usual `fonts/imported_projects/<namespace>/` would never be found.
- **Vanilla, datapack and mod structures stay as references.** Only a structure found in the `generated` folder of the world is packed.
- **`_e.png` is not added.** It is only read for `textures/model_cache/`, which is rebuilt from the model.
- **Companions reuse `PbrLinks`** for their suffixes. The editor files `.dat` and `.bbs-texture.dat` are not needed to play the film and are not added.
- **The format stays at version 1.** Older 3.0 builds can still open the file, but their safe import does not rewrite the new references; the original paths mode works.

## 4. Phases

Each one compiles, passes `python tools/check_film_project.py`, and is its own commit.

| Phase | Content | Done when |
|---|---|---|
| **FP0** | The walker and the paths, with collecting and rewriting moved onto them. No change of behavior | The current check passes untouched |
| **FP1** | Asset structures, with `structure_file` still read for old documents | A film with `assets:house` exports, and its safe import points at the copy |
| **FP2** | Roles through keyframes: models, particles, structures, fonts | Every model of a track travels and is rewritten, also in nested parts (`0/model`) |
| **FP3** | Fonts, with flat names on import | `Comic` becomes `<namespace>_Comic` and the file is there |
| **FP4** | Companions of textures | The three files stay next to the imported texture |
| **FP5** | Structures of the world | `minecraft:my_house` becomes an asset in the export; the open film keeps its reference |
| **FP6** | Notice that names the missing files (first ones and how many more), in the 22 languages | No generic error for a missing file |
| **FP7** | Roadmap row updated with what was really checked | — |

FP1 goes first after the base because it is the one that blocks an export. FP6 depends on question 1.

## 5. Verification

- **Code:** extend `FilmProjectCheck` with one round trip for each row of the table in section 1, in safe and original mode, plus a second export of what was imported. It protects data that users share, so it stays in the repository.
- **Localization:** `python tools/organize_lang.py --parity`, and a review of each language.
- **In game (needs your OK to run):** export a film with a structure of each kind, a label with a font, a model that changes and a texture with PBR; import it in a clean instance, with and without shaders.

## 6. Risks and unknowns

- **False positives.** A `font` or `structure` key of an addon with another meaning would be looked up. It would only produce a notice if the file does not exist, never a failed export (with option A of question 1).
- **Forms inside text.** Data saved as a string (`block_entity_data`, `mobNbt`) is not walked, so a model block placed by an action could need files that do not travel. Read in the code: a model block **item** is saved as a map, so its form is walked and its files travel. A model block **placed by an action** is SNBT text and its files do not travel, with no notice. Pending: it needs a reader and a writer of SNBT that lose nothing.
- **Playing on a server.** The client cannot read the structures of the world, so they go to the list of missing files.
- **2.2** is only a reference for the import modes; no code comes from it.

## 7. Questions (answered 2026-12-26: the recommended options)

1. **A file is missing: what does the export do?** Today a missing `assets:` file stops it, and the check requires that.
   - **A (recommended):** export anyway and name what is missing. A deleted texture should not block sharing a film.
   - **B:** stop, but name the file.
2. **Structures saved in the world: always packed?** Recommended: yes, without an option. The film does not look right without them, and they are small.
