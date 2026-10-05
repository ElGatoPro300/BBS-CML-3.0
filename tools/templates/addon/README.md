# BBS addon template

This is a reusable source template for a separate Fabric addon, not code automatically loaded by BBS. Its source sets demonstrate common/client separation and the API documented in [docs/ADDONS.md](../../../docs/ADDONS.md).

- `ExampleAddon`: form, clip, resource namespace and replay channel registration.
- `ExampleClientAddon`: translations, form section/panel, clip editor and track presentation.
- `ExampleForm`: model form with an animatable namespaced ValueFloat.
- `ExampleClip`: persistent camera lift value.
- `ForkDetection`: portable Fabric metadata lookup for multi-fork addons, returning `unknown` for forks without an identifier.
- `src/test/java`: optional Fabric startup regression entrypoints.

To start your own addon, copy this directory into your addon project and keep the `src/main`, `src/client` and `src/test` separation. Configure your project's Fabric Loom build for the matching BBS, Minecraft and Java versions; this template does not include a standalone Gradle project.

Customize the following before distributing your addon:

- Change the ID, name, version and entrypoint classes in `src/main/resources/fabric.mod.json`.
- Rename the `example.bbs` Java package and update its entrypoint references.
- Replace the `bbs_example` namespace consistently in registrations, property IDs, resource links, translation keys and the `assets/bbs_example` directory.
- Replace the example forms, camera clips, panels and tracks with your features. Keep common registrations in `ExampleAddon` and rendering/UI integrations in `ExampleClientAddon`.
- Keep `src/test/java` only if you want the optional regression fixture; its entrypoints are excluded from the normal development JAR.

For optional fork integrations, call `ForkDetection.getForkId()` and compare it with `"CML"`. This helper does not call a CML-only BBS method, so unidentified forks can retain generic behavior. The host BBS mod declares `custom.bbs:fork_id`; do not copy that host identity into your addon's metadata. See [fork identification](../../../docs/ADDONS.md#fork-identification-for-multi-fork-addons) for the contract and compatibility limits.

From the BBS workspace, first compile BBS with `./gradlew build`, then run `python tools/build_addon_example.py` or add `--verify` for the regression fixture. The script reads existing Loom launch metadata and cached dependencies without changing Gradle configuration. You can override the compilation classpath with `--classpath`.

The JAR is compiled in named development mappings. Load it through Fabric development `fabric.addMods`, not a production installation. Use the matching Loom remap workflow in your own addon project to produce a distribution JAR.

With verification enabled, common checks run on BBSReadyEvent and client checks run after CLIENT_STARTED. Results go to `bbs.example.reportDir`, or the development build directory by default. A report must contain only PASS lines; the presence of a JAR or a successful client launch alone does not prove all checks passed.

The example cube has no bundled texture. Assign a texture in the form editor to use it in a scene. The example form panel is available on model editors and disables its example property field for other form types.
