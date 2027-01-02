# AGENTS.md — BBS CML EDITION 3.0

This file provides guidance to all AI assistants (Cursor, Antigravity, Claude Code, Codex, Copilot) and developers working in this repository.

## Project Overview

**BBS CML EDITION 3.0** (also referred to as BBS 3.0) is the official next-generation release and continuation of **BBS CML Edition**, marking the direct evolution from version 2.2 to 3.0. 

Rather than continuing to patch legacy technical debt and architectural spaghetti accumulated across the 2.x lifecycle, **version 3.0 is a complete greenfield rewrite from scratch** undertaken specifically to:
1. Achieve total system optimization and high runtime performance.
2. Enforce strict Domain/Adapter separation and modular class boundaries.
3. Preserve the full product identity, workflows, and rich feature set of BBS CML Edition while rebuilding the underlying engine cleanly.

### Reference Codebases

- **Functional & Behavioral Specification**: [BBS CML Edition 2.2](https://github.com/ElGatoPro300/BBS-CML-EDITION) — defines *what* features, toolbars, clips, forms, and workflows exist for the user.
- **Lights**: [IRL CAL](https://github.com/ElGatoPro300/IRL-CAL) — the IRL lights of BBS CML (formerly the IRLights addon), a separate mod that uses the addon API of this one.
- **Structural & Modularity Benchmark**: [BBS FS](https://github.com/Wemppy4/bbs-fs) — architectural inspiration for clean UI shell design, unified dock layout, and finished component extractions.

### Changes that need both repositories

BBS CML 3.0 and [IRL CAL](https://github.com/ElGatoPro300/IRL-CAL) work together, and some fixes or features need a change in each one (the addon API, the lights of imported projects, the shaders). When a task needs the other repository:

1. **Ask the user** whether they already have IRL CAL on their PC, and whether you may look for it or they prefer to give you its folder. Do not ask again when the folder is already known.
2. Do not guess the folder, search the disk or clone the repository before they answer.
3. Read the `AGENTS.md` of the other repository before changing it, and follow its rules there.
4. Keep the change of each repository in its own commit, and tell the user which one has to be updated first, or the lowest version that it needs.
5. If they do not have it, finish what can be done here and tell them exactly what is left for the other side.

## ⚠️ Mandatory Engineering Standards (Read First)

ALL AI agents (Cursor, Antigravity, Claude Code, Copilot) and developers **MUST** strictly follow the two-part Feature Development Rules before writing, proposing, or modifying any code:

- **Part 1: Planning Protocol & AI Interaction**
  - Cursor: `.cursor/rules/FEATURE-RULES-PROTOCOL.mdc`
  - Antigravity / Generic: `.agents/rules/feature-rules-protocol.md`
  *(Enforces mandatory Phase 0–4 planning, NO code on first turn, search before create, and interrogation)*

- **Part 2: Architecture & Greenfield Standards**
  - Cursor: `.cursor/rules/FEATURE-RULES-ARCHITECTURE.mdc`
  - Antigravity / Generic: `.agents/rules/feature-rules-architecture.md`
  *(Enforces Domain/Adapter separation, DRY centralization, zero mutable global state, and strict LOC limits)*

## Strategic Roadmap & Architecture Docs

Before implementing or contributing any subsystem to BBS CML 3.0, you **must** consult:

1. [`docs/architecture/bbs-3.0-bootstrap-plan.md`](docs/architecture/bbs-3.0-bootstrap-plan.md) — 4-phase bootstrap roadmap, dependency order, Definition of Done, and anti-patterns.
2. [`docs/architecture/code-organization.md`](docs/architecture/code-organization.md) — Structural design patterns: Panels as Orchestrators, unified dock layout, zero-UI processors, pass pipelines, and lessons from BBS FS.
3. [`docs/architecture/ui-shell-alignment-plan.md`](docs/architecture/ui-shell-alignment-plan.md) — Wave plan to align the recent dashboard / CML UI shell (`9d8dabc` and follow-ups) with 3.0 rules.
4. `.cursor/rules/PROJECT-STRUCTURE.mdc` (or `.agents/rules/project-structure.md`) — Short feature map; **populated over time** when the developer asks to document a landed subsystem. Also see [`docs/architecture/README.md`](docs/architecture/README.md).

### Optional: Cursor + Antigravity CLI (`agy`) mode

When the user explicitly asks for **CLI mode** / **CLI + Cursor** / **modo CLI** (or similar), follow [`docs/architecture/subagent-agy.md`](docs/architecture/subagent-agy.md) and attach the matching stub (`.cursor/rules/SUBAGENT-AGY.mdc` or `.agents/rules/subagent-agy.md`). Default remains Cursor-only. Obey **break-even** there: skip `agy` on Auto-sized / trivia work; prefer CLI (and **CLI eco**) for Media / Fuerte / Muy fuerte; ingest a short **Digest**, do not re-dump Gemini output into the Cursor thread. After `agy` actually runs, report remaining Gemini and Claude+GPT quota percentages when readable.

For **terminal-primary** `agy` (Gemini implements one plan phase in a console, resting Cursor Auto), see [`docs/architecture/how-to-agy-terminal-phases.md`](docs/architecture/how-to-agy-terminal-phases.md).

## Build Commands

```bash
./gradlew build          # Build the project, for Minecraft 1.21.1
./gradlew build -Pmc=<version>   # Build it for another version (also with runClient and the rest)
./gradlew buildAll       # Build every version, one after another
./gradlew runClient      # Launch Minecraft client with the mod (primary testing method)
./gradlew runServer      # Launch Minecraft server
./gradlew jar            # Create JAR artifact only
./gradlew clean          # Clean build directory
```

**Java version.** The build runs with the Java of `gradle/gradle-daemon-jvm.properties` (25, which Fabric Loom needs), whatever `JAVA_HOME` is. Gradle finds it on the PC or downloads it. The mod is still compiled for the Java of its Minecraft version (21 for 1.21.1), set in `gradle/minecraft-targets.json`. Never set `org.gradle.java.home` in the repository: it is a path that only exists on one PC.

### Minecraft versions in one branch

One branch builds every version (the plan and its status are in [`docs/architecture/unified-master-plan.md`](docs/architecture/unified-master-plan.md)).

- `gradle/minecraft-targets.json` has the versions, and for each one its libraries, its Java and its `folders`.
- `src/main` and `src/client` are for all the versions. What only some have goes in `src/versions/<folder>/main` and `src/versions/<folder>/client`, and only the versions that list the folder take it. The build fails when a version has the same file twice (`checkVersionFolders`).
- What changes between versions goes in a small adapter of the package `mchorse.bbs_mod.platform`, with a class of the same name in each folder. The shared code calls the adapter and never asks for the version. Look there before using a class of the game that is not the same in all of them.
- The depth is compared, cleared and offset with `DepthConvention`: it is reversed since 26.2.
- Keys and mouse buttons are the ones of `InputCodes`, never the constants of GLFW: 26.3 uses SDL.
- The values of a program are set with `GpuUniform.of(program, name)`, which is `null` when it does not have it, never with its location: since 26.3 they are in blocks. A new value is declared in `BBSUniforms` too.
- 26.4 only has Vulkan: shared code never calls OpenGL (`GL11.gl…`), and its build fails if it does. Its numbers (`GL11.GL_ONE`) are fine. The state is read with `DrawState`, textures are bound with `TextureBinds` and their pixels read with `TextureReads`.
- `GlState.depthMask(true)` gives the depth back to what the program says. What has to write it always uses `GlState.writeDepth(true)`.
- A text that says something else in one version goes in `strings/version/<language>.json` of its folder, in every language.
- Shared code is Java 17: no `List.getFirst()` or anything newer.
- Vertices are written with `Vertices`, in the order of their format, and each one ends with `Vertices.end`. Without it 1.21.1 still draws and 1.20.x breaks.
- The state of the drawing is set with `GlState` and `DrawLook` (package `graphics`), never with `RenderSystem` or `GlStateManager`. The interface moves with `GuiMatrices` and fills its shapes with `GuiFill`, never with `context.pose()` and a builder.
- NBT is read with `Tags`, and entities are saved and loaded with `EntityData` (package `platform`), never with the getters of `CompoundTag` or `saveWithoutId`.
- A version with `unfinished` in the targets does not build whole yet: `buildAll` leaves it out.
- A mixin or a line of access that only some versions need goes in the `bbs.version.mixins.json`, `bbs.version.client.mixins.json` or `bbs.accesswidener` of their folder.
- **After a change, build and check only 1.21.1** (`./gradlew build`). Build every version (`buildAll`), or another one (`-Pmc`), only when the user asks for it: all of them take about 15 minutes, and the idea is to do it once, at the end of the day, for all the changes of that day.
- When a change may break another version (`src/versions`, mixins, rendering, or classes of the game that are not the same in all of them), say so at the end instead of building it, and name the versions to look at. Never say that a version works when it was not built.
- Each version builds in `build/targets/<version>`. The jars are left together in `build/libs`.
- `bbs-tools --mc <version> check ...` runs the checks on another version, which has to be built before.

There is no automated test suite yet — testing is done by running the mod in-game via `./gradlew runClient`. Domain modules should still be designed so they *can* be unit-tested as pure Java later (see FEATURE-RULES Part 2).

### Checks must not open the game

Verify with code checks only: compile and run `bbs-tools check <name>` (`tools/target/release/bbs-tools` or `cargo run --release --manifest-path tools/Cargo.toml --`) without `--client`. Do not run `runClient`, `runServer` or a check with `--client` (they are slow and take the cursor focus) unless the user asks for it. If a case can only be verified in game, say so, recommend it and ask before running it.

### Rust developer tools (`tools/`)

Developer CLI utilities (`organize-imports`, `organize-lang`, `check`, `check-fixture`, `build-addon-example`, `neoforge-launch`, `parity`, `actions-stuff`) live in the Rust crate at `tools/Cargo.toml` (`bbs-tools`). Build once with `cargo build --release --manifest-path tools/Cargo.toml` and invoke `tools/target/release/bbs-tools` (or `bbs-tools.exe` on Windows).

- **Missing Rust toolchain (All AI Assistants):** If `cargo` / `rustc` is not found in `PATH` (nor in `~/.cargo/bin`), **do not** install it silently and do not fall back to recreating Python scripts. Ask the user whether they want you to install Rust for them or if they prefer to install it manually.

### Parity between versions (`bbs-tools parity`)

What a version lost or does wrong compared with 1.21.1, the reference. The first four read the compiled classes of every built version (`./gradlew buildAll`; a build with only `-Pmc` clears the classes of the version before) and do not open the game. Run them when every version is built, which is when the user asks for it, above all after a change in `src/versions`:

- `parity mixins`: each mixin finds its place in the game of each version, and none is empty or unlisted.
- `parity state`: OpenGL from another thread, and state that is set directly while the game remembers another one (from then on it skips its own calls). Use the `rebind…` methods of `GlState` for what can have been bound directly.
- `parity draws`: what 1.21.1 uses and nothing calls in another version. `--only <class>` shows everything that a class does differently.
- `parity textures`: the pictures of the game that the mod asks for and a version does not have, because they moved or went away.
- `parity images --world <folder of run/saves> --film <ids> --ticks 0,20,40`: opens a copy of the world in each version, and leaves in `build/parity/differences` each tick beside the one of 1.21.1. `--stage` adds scenes of the tool (a form of each kind with each modifier, the curves of the sky, and the transparent captures; `--scene a,b` takes only those), and `--shaders <pack of run/shaderpacks>` draws it all with a pack. **It opens the game: ask the user first.**

A finding that is right is written down with `--accept <place> --reason "<why>"` (in `tools/parity/reviewed.json`), and comes back when what was found changes. Never accept one without having read both versions.

### Removed checks

Do not add a check that would rarely run or would protect little. A check written to verify something once is deleted as soon as it has served: keep it out of the commit (the scratch folder is the place for it).

Checks are pruned so they do not pile up: keep one only when a silent break would be costly (saved data, migrations, sync, a core system). A removed check and its sources can be recovered from the history of the commit that removed it. List each pruning commit here, with its hash once it exists:

- 2026-12-16, `307e3f296` `Chore(Tools): Prune the check scripts from 106 to 30`
- 2026-12-16, `Chore(Tools): Remove the unused check sources`

**Do not modify gradle configuration** — this is an explicit rule from CONTRIBUTING.md.

## Names of Minecraft

The code uses the **official Mojang names** (`Minecraft`, `PoseStack`, `Identifier`), never the ones of Yarn. This also holds for the text targets of the mixins and for `bbs.accesswidener`.

- The shared code uses **the names of 26.1** (`Identifier`, `GuiGraphicsExtractor`). The tables `gradle/names/<version>.tiny` give them to the older versions. A class that is missing there is added to the table of each older version, with its inner classes, and not solved with an adapter.
- 26.2 and 26.3 are not obfuscated, so their new names are put in a copy of the sources (`gradle/names/<version>.names`, explained in `gradle/source-names.gradle`). An error of those versions names a file of `build/targets/<version>/renamed`: fix the one of `src`, never the copy.
- A wrong text target of a mixin still compiles. Read the `Cannot remap` lines of the build: a new one is a mixin that does nothing in the game. Only `method_34586`, in `ExtendedShaderFadeMixin`, is expected. The ones whose target is a `class_…` come from other mods, when Loom prepares them.
- When two methods share their official name (`playSeededSound`, `drop`, `getEntities`), write the whole descriptor in the mixin.
- An `@Accessor` names its field (`@Accessor("speedOld")`), so its own name does not change with the version.

## Code Style (from CONTRIBUTING.md — strictly enforced)

- Braces on new lines: `if (condition)\n{\n    ...\n}`
- All instance field/method access must use `this.`
- Max ~150 lines per method
- Soft limit ~600–800 lines per class (zero god objects)
- Float/Double/Long literals require capital suffixes: `1F`, `2D`, `3L`
- No `var` keyword; no redundant generic type args: use `new ArrayList<>()` not `new ArrayList<String>()`
- Comments in English; inline body comments use `/* */` not `//`
- Field/method order per class: constants → static fields → instance fields → static constructor → static methods → constructors → instance methods
- Mandatory import organization: always run `bbs-tools organize-imports` (`tools/target/release/bbs-tools organize-imports`) on every code change to enforce strict import ordering.
- No pure AI-generated code (must be understood, architected, and manually tested)

## Mandatory Localization Rule - All AI Assistants

This rule applies to all AI assistants and developers, including generated UI templates and exported code.

- All developer-authored user-facing labels, tooltips, dialogs, notifications, default content, and enum descriptions must use centralized `UIKeys` / `IKey` backed by localization JSON files. Never hardcode displayed English or other natural-language text in Java, concatenate translated sentence fragments, or use literal `IKey.raw(...)` to bypass localization.
- Every added or changed translation key must be supplied in **every supported language** in the same change. English-only fallback copies, empty translations, and placeholders in non-English locales are prohibited.
- Review each translation in its actual target language: meaning, terminology, grammar, native script, formatting, and substitution placeholders. Parity checks do not establish linguistic correctness. If a translation cannot be verified confidently, explicitly report the uncertainty; never mark an English copy as a completed translation.
- Run `bbs-tools organize-lang --parity` (`tools/target/release/bbs-tools organize-lang --parity`), check JSON validity and placeholder parity, and inspect the changed strings for accidental English contamination. Verify language switching and translated UI labels in the client before reporting a localization change complete.
- Proper names, standard technical identifiers, file paths, serialized keys, and text supplied or imported by the user are data rather than developer-authored UI messages. Preserve these values; localize the surrounding labels and built-in defaults. Exported templates must preserve localization keys for built-in UI text instead of flattening them into English literals.
- These requirements override any older guidance treating translations outside `en_us` as optional or contributor-only.

## Core Architectural Boundaries

### Module Split
- `src/main/java/` — Server-side, domain logic, and shared infrastructure.
- `src/client/java/` — Client-only rendering, shaders, and UI.

### Domain vs Adapter Rule
- **Domain Layer**: Models, values, timeline math, keyframes, interpolation. Must be pure Java with **zero** `net.minecraft.*` imports.
- **Adapter Layer**: OpenGL state, Minecraft renderers, Fabric networking, Sodium/Iris hooks.
- **BBS CML 2.2 is a functional spec only**: Never copy-paste monolithic 2.2 files into 3.0. Reimplement cleanly using 3.0 orchestrators and passes.