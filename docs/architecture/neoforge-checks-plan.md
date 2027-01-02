# Checks for NeoForge (Sinytra Connector) — plan

**Status (2027-01-02): planned, nothing is written.** It starts when the parity work (`bbs-tools parity`) is finished and committed, because both change the same files of `tools/src/parity`.

## 1. Problem

The mod runs on NeoForge through Sinytra Connector, with the same jar as Fabric. Nothing checks it: `parity mixins` only looks at the game of Fabric, and NeoForge changes the code of the game. A mixin that finds its place on Fabric can miss it there, and today that is only seen by opening the game.

`neoforge-launch` also needs the Modrinth App and a profile made by hand, which only exists on one PC and has other mods in it.

## 2. Goals

- Find what fails on NeoForge **without opening the game**, as `parity` does between versions.
- An environment of the repository: no Modrinth App, no profile, the same versions for everybody.
- No change in Gradle or in the code of the mod.

Not in this plan: a native NeoForge build. The mod stays on Connector.

## 3. Versions

The newest ones on 2027-01-02. Read them again before starting, and keep them fixed after that.

| | 1.21.1 | 26.1.2 | 26.2 |
|---|---|---|---|
| NeoForge | 21.1.269 | 26.1.2.132 | 26.2.0.96 |
| Connector (all are beta) | 2.0.0-beta.17+1.21.1 | 3.0.0-beta.7+26.1.2 | 3.1.0-beta.4+26.2 |
| Forgified Fabric API | 0.116.15+2.3.6+1.21.1 | 0.155.3+26.1.2+3.5.10 | 0.161.0+26.2+4.0.2 |
| Launchpad (Connector needs it on 26.x) | not needed | 1.10.2+26.1.2 | 1.10.2+26.2 |
| Sodium | 0.8.15 | 0.9.4 | 0.9.4 |
| Iris | 1.8.14-beta.1 | 1.11.4 | 1.11.4 |
| Sodium that this Iris declares | 0.8.13 | 0.9.2 | 0.9.2 |

- **Iris and Sodium.** The table takes the newest of each. The Modrinth page of each Iris names an older Sodium. On 1.21.1, Iris 1.8.14-beta.1 and Sodium 0.8.15 are already installed together in the developer's profile. On 26.x the pair is not tested: if it fails, use the Sodium of the last row.
- **Fabric API on 1.21.1.** The mod is built with 0.116.17, and the forgified one is on 0.116.15. What the mod uses and only the newer one has would fail on NeoForge: phase 1 looks for exactly this. On 26.1.2 and 26.2 both are the same.
- **NeoForge 21.1.269** is one build newer than the one of the developer's profile (21.1.268).

Without Connector on 2027-01-02, so out of the plan until it exists: 1.20.4, 1.21.4, 1.21.11, 26.3 and 26.4. Minecraft 1.20.1 has one for Forge (1.0.0-beta.49), not for NeoForge: it would be another environment and is left out.

## 4. Environment

Everything goes in `run/neoforge/<version>/`. Git ignores `run/`, and `./gradlew clean` does not delete it.

- **NeoForge**: its installer, from `maven.neoforged.net`. It downloads Minecraft and the libraries, and makes the patched game.
- **The mods**: from the Maven of Modrinth (`api.modrinth.com/maven`), the server that `build.gradle` already uses for Sodium and Iris.
- Each file is compared with a hash written in `tools/neoforge/versions.json`. One that is different stops the setup.

## 5. Phases

Each phase ends with its results shown to the developer before the next one starts.

### Phase 0 — Try the installer

Run the installer by hand in an empty folder. It is made for the folder of a launcher, and may ask for a `launcher_profiles.json`: an empty one may be enough. **If it does not work in a folder of ours, the plan stops here and is thought again.**

Done when: the patched game of 1.21.1 is in our folder, and the names of its classes are the ones of Mojang.

### Phase 1 — The game and Fabric API, on 1.21.1

- `bbs-tools neoforge setup`: downloads, compares the hashes and runs the installer. It does nothing when all is there.
- `bbs-tools parity neoforge`: reads the compiled classes of the mod (`build/targets/1.21.1`) against the game of NeoForge.
  - Mixins: the rules of `parity mixins`, unchanged, on the other game.
  - Fabric API: every class, method and field of `net.fabricmc` that the mod uses exists in the forgified one.
- What already fails on Fabric is not repeated.

Done when: each finding is fixed, or accepted with its reason. To prove that the check works, take out the descriptor of the target of `bbs$growUp` in `TadpoleEntityMixin` for a moment: it has to be found.

### Phase 2 — Iris and Sodium

The mixins into Iris and Sodium, and what the mod calls of them, against their NeoForge jars. Their versions are not the ones that the mod is built with (Sodium 0.6.13 and Iris 1.8.8 on 1.21.1), so expect more findings here.

### Phase 3 — Opening the game

- `bbs-tools neoforge run`: opens the game from our folder, with only Connector, Forgified Fabric API, Sodium, Iris and the mod.
- `--smoke`: closes it at the title screen, and fails if the log has an error of a mixin or of the mod.
- It replaces `neoforge-launch`. The Gradle tasks `deployNeoForge` and `runClientNeoForge` use the old one: **removing or changing them needs the permission of the developer.**

It opens the game: ask before every run.

### Phase 4 — 26.1.2 and 26.2

Phases 1 to 3 for them. NeoForge prepares its game in another way on 26.x, so phase 0 is repeated for each one.

### Later, if it is worth it

`parity images` between Fabric and NeoForge. It is the only one that would see the visual bugs: shadows of Iris, glint, framebuffers.

## 6. Files of phase 1

| File | Change |
|---|---|
| `tools/neoforge/versions.json` | New. Versions and hashes |
| `tools/src/neoforge_env.rs` | New. Download, hashes and installer |
| `tools/src/parity/neoforge.rs` | New. Joins the game of NeoForge with the rules, and looks at Fabric API |
| `tools/src/parity/workspace.rs` | `Version` can be opened with other libraries, and reads the jars inside a jar (`META-INF/jarjar`) |
| `tools/src/parity/mod.rs`, `tools/src/main.rs` | The new commands |
| `AGENTS.md` | How and when to run it |

`mixins.rs`, `classfile.rs` and `reviewed.rs` are used as they are. Look at them again when starting, as the parity work may have changed them.

## 7. Risks

- **Findings that are not real.** Connector adapts some mixins when it loads them, and the check reads them before that. They are accepted one by one in `tools/parity/reviewed.json`, never as a group.
- **Failures that it does not see.** What goes wrong in the conversion of Connector, or only in the picture. Phase 3 covers the first one in part.
- **Connector is beta.** A new version is a change of `versions.json` and a new run of the check, in a commit of its own.

## 8. Before starting

- [ ] The parity work is finished and committed.
- [ ] The versions of section 3 are read again.
- [ ] The developer allows the downloads of phase 0: `neoforge-21.1.269-installer.jar` (7 MB, `maven.neoforged.net`) and what it downloads by itself. Phase 1 adds the Forgified Fabric API (5.6 MB).
- [ ] The developer decides what happens with the two Gradle tasks (only for phase 3).
