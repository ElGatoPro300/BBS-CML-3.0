# BBS CML 3.0

**BBS CML 3.0** is the official next-generation release of BBS CML: a **greenfield rewrite** from version 2.2, aimed at eliminating legacy technical debt while preserving product workflows and features.

BBS CML 3.0 is built on top of **version 1.10** of the [BBS FS fork (`Wemppy4/bbs-mod`)](https://github.com/Wemppy4/bbs-mod) for Fabric, supporting **1.20.1, 1.20.4, 1.21.1, 1.21.4, 1.21.11, 26.1.2, 26.2, 26.3, and 26.4.1**. It works on Forge and NeoForge as well using Sinytra Connector mod. Its main task is to facilitate making animated content within Minecraft. For more information, see BBS CML's [Modrinth](https://modrinth.com/mod/bbs-cml-edition) or [CurseForge](https://www.curseforge.com/minecraft/mc-mods/bbs-cml-edition) pages.

This repository is the source code of BBS CML 3.0.

If you'd like to contribute to BBS CML code-wise, all contributions are welcome as long as they are well-reviewed and don't break the code.

See `LICENSE.md` for information about the license.

## Supported Minecraft versions & branches

The base version on the **`master`** branch is **Minecraft 1.21.1** (Fabric). Other supported Minecraft versions are maintained on their own branches:

| Minecraft Version | Branch | Notes |
|-------------------|--------|-------|
| 1.20.1 | `1.20.1` | Fabric |
| 1.20.4 | `1.20.4` | Fabric |
| **1.21.1** | **`master`** | **Base version (`master`)** — Fabric |
| 1.21.4 | `1.21.4` | Fabric |
| 1.21.11 | `1.21.11` | Fabric |
| 26.1.2 | `26.1` | Fabric |
| 26.2 | `26.2` | Fabric |
| 26.3 | `26.3` | Fabric |
| 26.4.1 | `26.4` | Fabric |

## Lights: IRL CAL

The IRL lights of BBS CML (point lights, spotlights and area lights with shadows and volumetric light, formerly the IRLights addon) are **[IRL CAL](https://github.com/ElGatoPro300/IRL-CAL)**. It is a separate mod with its own repository: install it next to BBS CML to use them.

- It needs **BBS CML 3.1 or later** and is available for the same Minecraft versions as the table above.
- Its lights are only seen with [Iris](https://modrinth.com/mod/iris) and a shader pack that supports them: the vanilla one that IRL CAL includes, or another one patched with it.

## Required mods

The client needs [Fabric API](https://modrinth.com/mod/fabric-api), [Sodium](https://modrinth.com/mod/sodium) and [Iris](https://modrinth.com/mod/iris): without Sodium or Iris the game does not open and says which one is missing. Any version of them made for your Minecraft version is accepted. A dedicated server only needs Fabric API.

## Building

The Java that builds the project is set in `gradle/gradle-daemon-jvm.properties`: **Java 25**. Gradle finds it on your PC or downloads it, so it is the same for everyone. The mod itself is compiled for the Java of its Minecraft version (21 for Minecraft 1.21.1). To start Gradle you only need any Java 17 or later.

```bash
./gradlew build
```

This builds Minecraft 1.21.1. Add `-Pmc=<version>` for another version of `gradle/minecraft-targets.json`, or use `./gradlew buildAll` for all of them. The jars are left in `build/libs`.

## What this repository is

- A ground-up rebuild with strict Domain/Adapter separation, modular UI (unified dock / orchestrator panels), and maintainable class boundaries.
- **Not** a drop-in continuation of the 2.x codebase (do not expect to paste 2.2 god-files here).

## Reference codebases

| Role | Repository |
|------|------------|
| Base fork (v1.10) | [BBS FS fork (`Wemppy4/bbs-mod`)](https://github.com/Wemppy4/bbs-mod) |
| Functional / behavioral specification | [BBS CML 2.2](https://github.com/ElGatoPro300/BBS-CML-EDITION) |
| Lights (IRL CAL) | [IRL CAL](https://github.com/ElGatoPro300/IRL-CAL) |
| Structural / modularity benchmark | [BBS FS](https://github.com/Wemppy4/bbs-fs) |

## Agent & contributor entry points

- `AGENTS.md` — build commands, code style, Domain vs Adapter overview
- `.cursor/rules/` / `.agents/rules/` — FEATURE-RULES (Part 1 + Part 2) and `PROJECT-STRUCTURE` (feature map, populated over time)
- `docs/architecture/bbs-3.0-bootstrap-plan.md` — implementation phases and dependency order
- `docs/architecture/code-organization.md` — orchestrators, dock, processors, pass pipelines
- `CONTRIBUTING.md` — formatting and contribution rules
- `LICENSE.md` — license

For Modrinth / CurseForge pages of the published CML line, see the 2.2 project listings until 3.0 ships.

## BBS 3.0 concept drafts

| Doc | Topic |
|-----|--------|
| [docs/architecture/bbs-3.0-modifiers-and-variables.md](docs/architecture/bbs-3.0-modifiers-and-variables.md) | Future Modifiers and Variables timelines |
| [docs/architecture/bone-remap-pose-keyframes.md](docs/architecture/bone-remap-pose-keyframes.md) | Bone/limb rename remap for pose keyframes |
| [docs/architecture/master_color_masks_plan.md](docs/architecture/master_color_masks_plan.md) | Color Masks / Color Transforms redesign |
