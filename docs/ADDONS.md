# BBS CML 3.0 addon API

The API version is **1** (BBS CML 3.0 pre-release baseline). API version describes the supported contracts here; it does not promise compatibility with arbitrary internal classes across BBS or Minecraft releases.

## Quick start

Create a Fabric mod for Minecraft 1.21.1 and Java 21. Declare a dependency on `bbs` and compile against matching BBS named development classes/sources using your addon development environment. Keep Minecraft client code in the client source set.

```json
{
    "schemaVersion": 1,
    "id": "my_addon",
    "version": "1.0.0",
    "environment": "*",
    "entrypoints": {
        "bbs-addon": ["example.MyAddon"],
        "bbs-client-addon": ["example.MyClientAddon"]
    },
    "depends": {
        "bbs": "*",
        "minecraft": "~1.21.1",
        "java": ">=21"
    }
}
```

Both classes implement `BBSAddonMod`. A common entrypoint must not import client classes; it also executes on dedicated servers. A client entrypoint receives client registration events, not the common startup events that already occurred.

```java
public class MyAddon implements BBSAddonMod
{
    @Override
    public int requiredApiVersion()
    {
        return 1;
    }

    @Subscribe
    public void forms(RegisterFormsEvent event)
    {
        event.register(Link.create("my_addon:model"), MyForm.class);
    }
}
```

`initialize(AddonContext)` runs before subscribing, with the Fabric mod ID, COMMON/CLIENT side and API version. It is for entrypoint setup; services are obtained through registration and ready events. `shutdown(AddonContext)` runs once per loaded entrypoint on process shutdown. Closing an integrated server/world does not shut down common addons in the client process. An entrypoint's constructor, API-version rejection or initialization failure is logged with its mod ID and does not stop loading other BBS addon entrypoints. Fabric dependency-resolution failures still belong to Fabric's startup process.

Use separate entrypoint instances for common and client responsibilities. Registration events occur once at startup unless explicitly described otherwise; this API does not reload addon JARs in a running JVM.

## Fork identification for multi-fork addons

The running distribution declares its identity in the **BBS mod's** Fabric metadata, not in each addon's metadata:

```json
"custom": {
    "bbs:fork_id": "CML"
}
```

`BBSApi.getForkId()` reads that metadata at runtime and returns `CML` for this distribution. It returns `unknown` when the mod/key is absent, the value is not a string, or the string is blank. IDs are case-sensitive; surrounding whitespace is stripped. Fork maintainers adopting this convention should use their own stable ID while retaining the `bbs:fork_id` key. The mod ID remains `bbs`.

For an addon targeting forks that may lack this API method, use the template's `ForkDetection.getForkId()`. It reads Fabric metadata directly without linking to CML-only methods:

```java
String forkId = ForkDetection.getForkId();

if ("CML".equals(forkId))
{
    /* Enable integration supported by this fork and the required API version. */
}
```

Treat `unknown` as an unidentified distribution and retain the addon's generic behavior. A fork ID does not establish API/feature compatibility: check the relevant contracts separately and isolate optional fork-specific classes so other forks do not load them. This convention identifies forks that publish it; it cannot infer identities for forks that omit it. No automatic addon rejection or new dependency requirement is introduced.

## Event bus

- Annotate a method taking one reference-type parameter with `@Subscribe`.
- Private and inherited methods are supported. A most-specific declaration overrides the inherited declaration with that signature.
- Registration is idempotent by object identity. `EventBus.unregister(instance)` removes subscriptions of that exact instance.
- Exact event type executes first, then superclass event types, then interface event types. An interface reached through multiple inheritance paths dispatches once.
- `@Subscribe(priority = 10)` executes before priority 0 **within the same event type**. Equal priority preserves registration order; methods within a class are collected in signature order.
- Invalid annotated signatures reject registration before adding its subscriptions.
- An in-flight dispatch uses a snapshot of that event type's subscribers. Removing a listener does not undo calls already in that snapshot.
- Subscriber exceptions are logged and other subscribers continue. Fatal JVM errors are not recoverable addon failures.
- Events run on the calling thread. Use Minecraft/Fabric scheduling when an operation requires the game thread.

## Startup phases and extension points

| Phase | Events / capabilities |
| --- | --- |
| Common discovery | `bbs-addon`, initialization and API check |
| Common resources | `RegisterSourcePacksEvent` |
| Common keyframe types | `RegisterKeyframeFactoriesEvent` |
| Common forms | `RegisterFormsEvent`, `RegisterFormModifiersEvent` |
| Common replay channels | `RegisterReplayTracksEvent`; definitions close after this event |
| Common clips | `RegisterCameraClipsEvent`, `RegisterActionClipsEvent` |
| Common settings | `RegisterSettingsEvent` |
| Common ready | `BBSReadyEvent` |
| Client discovery | `bbs-client-addon`, initialization and API check |
| Client resources/UI preparation | `RegisterL10nEvent`, `RegisterModelLoadersEvent`, `RegisterFormSectionsEvent`, `RegisterKeybindsEvent`, `RegisterClientSettingsEvent` |
| Client clip implementations | `RegisterClientCameraClipsEvent`, after BBS replaces its common implementations |
| Client editor registrations | `RegisterFormRenderersEvent`, `RegisterFormEditorsEvent`, `RegisterFormPanelsEvent`, `RegisterClipPanelsEvent`, `RegisterKeyframeEditorsEvent`, `RegisterClipRenderersEvent`, `RegisterValueWidgetsEvent`, `RegisterPreviewOverlaysEvent`, `RegisterImportersEvent`, `RegisterMcpToolsEvent` (once the game has started) |
| Client track presentation | `RegisterTrackPresentationEvent`; descriptors close after validation |
| Client ready | `BBSClientReadyEvent` |

`RegisterDashboardPanelsEvent` runs when a dashboard is constructed. `L10nReloadEvent` runs on language reload. Fabric-backed `FilmEvents`, `FormRenderEvents` and `ModelBlockEntityUpdateCallback` provide their documented runtime callbacks. These callbacks are distinct from the reflection EventBus: callback owners must manage their own failure handling and resources.

A ready event means BBS service initialization has finished; it does not imply that a Minecraft world is loaded. The render window and client lifecycle may require a later `CLIENT_STARTED` callback. Always check for an available world/player.

## Forms, clips and custom values

Register namespaced type IDs. Registered classes need public no-argument constructors. `MapFactory` stores type, inverse ID and metadata consistently; `copy()` preserves metadata and `unregister(String/Link)` removes the selected ID and its metadata. A class may have multiple legacy IDs; the latest registration is its canonical serialization ID, and surviving aliases remain usable when one is removed. Registry metadata objects are shared by a copy, not deep-cloned.

Existing `MapFactory.register` still permits intentional replacements for compatibility. New replay/presentation registration rejects duplicate IDs; presentation replacement must use `event.registry().replace(descriptor)` explicitly.

Store persistent addon fields as Values and add them to the form/clip group. Values with keyframe factories become animatable form properties. Register a new factory before defining channels that use it. Register widgets/keyframe editors when a custom Value/factory requires its own UI.

`RegisterFormModifiersEvent` adds property initialization callbacks to forms created by `FormArchitect`. A direct Java `new ModelForm()` does not run those callbacks. A custom form's own constructor should initialize its required Values. Form renderers and editors can inherit the registered implementation of a superclass; register explicit implementations when behavior differs.

Property aliases are declared with `FormPropertyAliases.register(oldName, canonicalName)`. Chained aliases resolve; cycles are rejected atomically. Canonical keys take precedence over legacy keys during loading. Full property paths and property-leaf aliases preserve numeric bodypart prefixes, e.g. `0/old_strength` resolves to `0/my_addon:strength`.

Unavailable namespaced form properties and unavailable keyframe-factory channels are preserved as invisible `ValueOpaque` data. Replay channels with absent definitions are also preserved. They are not executed or editable until their definition/factory returns on a later startup. Preservation does not turn an unknown form type or arbitrary unknown clip type into a renderable object; addons should avoid saving projects after removing addons that define entire forms/clips without first migrating those types.

## Replay tracks: capture, edit, save and apply

Define a common track during `RegisterReplayTracksEvent`:

```java
event.register(
    new ReplayTrack<>("my_addon:signal", KeyframeFactories.FLOAT,
        ReplayTrack.Category.ACTIONS, "actions"),
    context -> context.entity().getExtraVariables()[9],
    (context, value) -> context.entity().getExtraVariables()[9] = value
);
```

The ID must be namespaced. The factory must already be registered. Category selects the existing Player or Actions editor tab. `recordingGroup` determines which recording group captures the channel, and which active recording group excludes it from playback. Use existing recorder groups such as `actions`, `position` or `rotation` for normal recorder controls.

Capture/application callbacks receive `ReplayTrackContext(entity, tick, keyframes)`. Use the `IEntity` abstraction so callbacks support synthetic replays and vanilla-backed actors. Captured and interpolated values are copied through the factory. Empty channels do not apply. Null capture or application callbacks are allowed for manually edited or data-only channels. Callback failures are logged once and that callback is disabled until restart, so a failing extension does not log every tick.

Definitions attach to every new `ReplayKeyframes`; normal save/load, shift and recording-copy operations include these channels. Actor playback invokes the same addon application path on the side executing the actor animation adapter. Design callbacks to tolerate both sides, and do not perform a server-authoritative action twice in an integrated game.

## Track presentation and bodyparts

In `RegisterTrackPresentationEvent` register:

```java
event.register(new TrackPresentation(
    "my_addon:signal", "my_addon.track.signal", 0x51d4c6,
    "my_addon:controls", "my_addon.group.controls", "", 0
));
```

Fields are ID, translation key, RGB color, namespaced group ID, group translation key, parent ID (empty for root), and order. Register a presentation for the parent as well as its children. Parents and children must share a group. Missing parents and cycles are rejected with diagnostics without aborting all addon loading. The registry supports forward parent declarations during the event.

Presentation can also target an existing property/clip channel. A property-name descriptor applies to that property on bodyparts, e.g. `my_addon:strength` also matches `0/my_addon:strength`. A full path descriptor overrides only that path. Bodypart containers retain their names and grouping. Custom colors and translated labels are applied in the shared layout. Parent relationships are wired in the replay editor; standalone clip layouts group/order descriptors but do not add replay expand/collapse relationships.

New top-level editor tabs are not created by these descriptors; addons can use the existing panel/dashboard hooks for a fully custom editor surface.

## Resources, models and translations

`RegisterSourcePacksEvent.registerAddon("my_addon", MyAddon.class)` exposes resources under:

```text
assets/my_addon/assets/proof.txt
assets/my_addon/assets/strings/en_us.json
assets/my_addon/assets/models/example/example.bbs.json
```

Access them using `Link.create("my_addon:proof.txt")`. Model paths can use a full namespaced ID such as `my_addon:models/example`; `ModelManager.loadModel(Link)` also accepts a Link directly. The model chooser discovers registered namespaces. Add model formats through `RegisterModelLoadersEvent`; built-in loaders are attempted first.

Register translations before the first load with `event.l10n.registerOne(language -> Link.create("my_addon:strings/" + language + ".json"))`. Provide every supported language or register an explicit default-language fallback with the list-based registration method. UI labels must use translation keys.

## Minecraft access and networking

`VanillaAccess.wrap(Entity)` provides `IEntity`. `unwrap(IEntity)` and `living(IEntity)` return Optional because synthetic entities have no vanilla Entity. `activeItem` returns a copied stack and `itemUseTicks` returns current vanilla use time when available.

Client-only `ClientVanillaAccess` provides the client and optional player/world/camera entity, plus `execute(Runnable)` to schedule client work. These are concrete supported operations, not an unrestricted reflection bridge.

Custom Values and replay channels travel through existing BBS film/form serialization when those data are synchronized. For addon-specific gameplay messages, use Fabric's typed payload registration/receivers on both sides and your own namespace. BBS does not need a second packet bus or a conflicting set of numeric packet IDs. Keep permissions and authoritative changes on the server. Define installation requirements through Fabric metadata rather than assuming another player's client has the addon.

## Render, editor and settings hooks

These hooks let a rendering or editor addon work without mixins into BBS.

**Form drawing.** `FormRenderEvents.BEFORE/AFTER` run around every form BBS draws. BBS restores the depth state (test, function, write mask) and the culling after the `BEFORE` and the `AFTER` listeners, so a listener that flushes a vertex consumer (vanilla render layers end with the depth test off) no longer makes the next form drawn without a render layer — a billboard, a video, a framebuffer — show through the world. Nothing is restored, and nothing is queried, for an event with no listener.

**Form palette.** `RegisterFormSectionsEvent.registerExtraForm(Supplier<Form>)` adds a form at the end of BBS's own "Extra" category. The supplier runs each time the palette is built and must return a new form.

**Editor viewports.** `EditorViewportEvents` has, for the film editor (`UIFilmController`) and for the form editor (`UIPickableFormRenderer`), a mouse click and a mouse release (`FILM_MOUSE_CLICKED`, `FILM_MOUSE_RELEASED`, `FORM_MOUSE_CLICKED`, `FORM_MOUSE_RELEASED`) and a frame (`FILM_FRAME`, when the film viewport draws its HUD; `FORM_FRAME`, after the form editor drew its form). A mouse listener that returns `true` consumes the click before BBS's picking and gizmo. While an actor is being controlled the film viewport does not dispatch its mouse events.

**Keyframe rows.** `KeyframeSheetEvents.CREATED` runs when a `UIKeyframeSheet` is made, with its id, channel, property and bone flag set; a listener can restyle it (color, `icon(...)`).

**Keyframe editors by property.** `RegisterKeyframeEditorsEvent.registerProperty(name, editor)` now chains: the last registered editor of a property name is asked first, and when it returns `null` (the property of another form with the same name) the previous one is asked, then the editor of the keyframe factory. An addon can take `color` or `intensity` for its own forms without replacing BBS's editor for everyone else.

**Property application.** `FormPropertyInterceptors.register(interceptor)` (common) lets an addon apply a replay's property channel itself. The interceptor receives the played form, the channel (its id is the property path), the tick and the blend, and returns `true` when it handled the channel; BBS then skips it. It runs for every channel every frame on the side that plays the replay: keep the check cheap.

**Soft transparency.** `SoftTransparencyEvents.DEFER` lets a listener forbid holding draws back right now (an addon's own shadow bake must get them at once). `SUBMIT` wraps a held draw, to carry the state of its submission to the moment it runs; BBS's own scopes wrap what the listeners return. `ENTRY_DRAW` runs right before a held draw, after BBS set its matrices, fog, depth and blending.

**Settings panel.** `SettingsBuilder.category(id, icon)` gives a category of an addon's settings its own icon. `SettingsPanelEvents.BEFORE_OPTIONS/AFTER_OPTIONS` run around the building of the options of a category, with the settings owner, the category, the option list (its first child is the header), the lower-case filter and a refresh callback. Check the owner's id: category ids are only unique within one owner. Labels must use translation keys, as everywhere else.

**Model blocks and structures.** `ModelBlockApi.getDrawnTransform(block, tickDelta)` is the transform a model block is drawn with, also when it looks at the camera; `FormBoundsApi.getStructure(form)` is the size of a structure, or `null` while it is not loaded. Both are for what has to be placed before BBS draws, such as lights and shadows. Since BBS 3.1.

## Lights of imported projects

An addon with lights of its own can make the lights of the projects of other programs (Mine-imator today). Without one they are the light of BBS, which has no color, cone or shadows. Since BBS 3.1.

`ImportedLights.register(provider)`, from the common entrypoint, gets an `ImportedLight` and returns an `ImportedLightForm`, or `null` to leave it to the others. The last one registered is asked first.

```java
ImportedLights.register((light) ->
{
    if (light.kind() != ImportedLight.Kind.POINT)
    {
        return null;
    }

    MyLightForm form = new MyLightForm();

    return new ImportedLightForm(form)
        .color(form.color)
        .amount(form.radius, ImportedLight::range, 0.01D)
        .choice(form.shadows, ImportedLight::shadows);
});
```

- `color` takes the color of the light as it is, or the one a function gives when the form lights with it in another way.
- `amount` and `color` go from one keyframe to the next; `choice` jumps. The importer reads the light at every frame and writes keyframes only for what changes.
- A spotlight points along the Z axis of the form. Distances are in blocks.
- The importer sets the place, the visibility and the name. Only the kind of a light is the same in the whole project.

## Film editor automation

`mchorse.bbs_mod.api.client.editor` lets a client addon (a script runner, an importer, an MCP server or any other bridge to an external program) drive the film editor. It is `@Experimental`. The MCP server of BBS uses it too; an addon with another bridge brings its own transport and decides who may call it.

| Class | Use |
|---|---|
| `FilmEditorApi` | List, read, open, create and save films; edit the open one; undo and redo; tick, playback and picked replay |
| `EditorCatalogApi` | Ids of forms, clips, keyframe types, interpolations, models and assets; bones, shape keys and animations of a model; animatable properties of a form |
| `ViewportCaptureApi` | PNG of the film viewport without the interface |
| `FilmExportApi` | Record the open film as a video, follow it and stop it |
| `ModelBlockEditorApi` | List, read and change the model blocks around the player, with undo |
| `DocumentEditorApi` | List, open, read, change and save particle effects and model settings, with undo |
| `api.values.ValueTree` | Describe and read any value of a film by path |
| `api.film.FilmEdits` | Set data by path, add clips, find channels, insert and remove keyframes |

`FilmEditorApi.edit` hands out a copy of the open film. What the callback changed is applied as one undo step and goes to the server and to the collaborators like an edit of the user. If the callback throws, the film is left alone.

```java
/* From a thread of the addon */
List<List<String>> changed = MinecraftClient.getInstance().submit(() -> FilmEditorApi.edit((film) ->
{
    Replay replay = film.replays.getList().get(0);

    FilmEdits.insertKeyframe(FilmEdits.getChannel(replay, "x"), 0F, new DoubleType(10D), "linear");
    FilmEdits.insertKeyframe(FilmEdits.getChannel(replay, "x"), 40F, new DoubleType(25D), "sine_inout");
    FilmEdits.addClip(film.camera, "bbs:idle", 0, 40, -1, null);
})).get(10, TimeUnit.SECONDS);
```

Rules:

- Everything runs on the client thread and throws `IllegalStateException` elsewhere, except the plain lists of types in `EditorCatalogApi`, `ValueTree` and `FilmEdits`. Never block the client thread on a returned future.
- Edits, undo, playback and captures need the film editor on screen. Refusals are a `FilmEditorException` with a `Reason` (`READ_ONLY`, `BUSY`, `UNSAVED_CHANGES`, `DELEGATED`...). Translate the reason; the message is technical.
- A path is a list of segments, not a joined string: the id of a form property can contain a slash, as in `["replays", "0", "properties", "0/color"]`.
- `edit` does not save. Group related changes in one call, since each call copies the film.
- Loading data is lenient, as in the film files. `FilmEdits.set` returns the data that the value ended up with, so compare it when the input is not trusted.
- `EditorCatalogApi.describeModel` returns null while the model loads: retry while `isModelPending` is true.
- A capture shows the last drawn frame, so wait a couple of frames after an edit or a change of tick.

### Tools for the MCP server

An addon can add tools to the [MCP server](MCP.md) with `RegisterMcpToolsEvent`:

```java
@Subscribe
public void onMcpTools(RegisterMcpToolsEvent event)
{
    event.register(new McpTool("my_addon_count", "Number of replays of the open film.", McpPermission.READ,
        new JsonSchemaBuilder().build(), (arguments) ->
            McpToolResult.text(String.valueOf(ClientThreadCall.run(() -> FilmEditorApi.copyOpenFilm().replays.getList().size())))));
}
```

- The handler runs on a thread of the server. Go through `ClientThreadCall` for anything of the game.
- The description is for the AI and stays in English. Say what the tool does and when it is refused.
- Pick the permission that fits what the tool does, and use the constructor with a confirmation for what cannot be undone.
- If the tool changes the open film, call `McpLimitsGuard.requireOpenFilm()` before it, in the same `ClientThreadCall`. `requireFilm`, `requireFile` and `requireCommand` are for the other limits of the user.
- Throw `McpToolException` with what the AI has to know to try again.

## Film editor interface

An addon can change the look of the film editor without mixins into it. This part is `@Experimental` too.

**Bars.** `RegisterFilmInterfaceEvent.register(Supplier<FilmInterface>)` says which bars the editor has: menu bar, project tabs, column of icons on either side, gizmo bar, and icons of the addon in the column and under the preview. The supplier returns null to leave the interface as it is; the last registered one is asked first. Call `FilmInterfaceApi.refresh()` when a setting of the addon changes the answer. The menu bar comes back by itself in the other panels.

**Panels.** `FilmInterfaceApi.getLayout()` and `setLayout(FilmLayout)` read and replace the arrangement of the dock. `FilmLayout` has the ids of the panels, and `FilmLayout.createDefault()` is the one of BBS. `setLayout` replaces the layout of the user: keep the one from `getLayout()` to give it back.

**Actors window.** `FilmInterfaceApi.toggleActors(right, width)` shows the Actors and Properties panels in a window, for a layout that hides them.

**Close button of an embedded view.** `UIClips.getEmbeddedCloseButton()` can be placed once; it keeps its place.

```java
@Subscribe
public void onInterface(RegisterFilmInterfaceEvent event)
{
    event.register(() -> !MySettings.CLASSIC.get() ? null : FilmInterface.DEFAULT
        .withMenuBar(false)
        .withTabs(false)
        .withGizmoBar(false)
        .withSideBar(FilmInterface.SideBar.RIGHT, (panel) -> List.of(
            new UIIcon(Icons.GEAR, (b) -> panel.dashboard.openSettings()))));
}
```

An interface without the menu bar must have its own way to the settings, as in the example.

## Multiplayer, commands and morph transports

These hooks let addons integrate cleanly with BBS's unified `/bbs` command tree, collaborative permissions, per-server local mode, and external morph synchronization (such as friend-to-friend relays on servers without BBS).

- **Unified `/bbs` commands (`RegisterBBSCommandsEvent`)**: Posted on `BBSMod.events` during command registration. Call `event.register(CommandManager.literal("my_addon")...)` to mount your subcommand tree under `/bbs`. Built-in categories (`morph`, `film`, `world`, `collab`, `system`) are reserved and rejected with a warning.
- **Server morph facade (`ServerMorphApi`)**: `ServerMorphApi.getMorph(player)` and `ServerMorphApi.setMorph(player, form)` read or update a player's morph on the server and broadcast it to tracking clients.
- **Collaborative permissions & locks (`CollabApi`)**: Read-only server facade exposing `isPermissionsActive()`, `getPermissionLevel(player)`, `canEdit(player, BbsOpDomain)`, `canEditAsset(player, AssetLockType, id)`, and `canWriteFilm(player, filmId)`.
- **Client session state (`ClientSessionApi`, `ClientSessionChangedEvent`)**: Query `ClientSessionApi.getMode()` (`DISCONNECTED`, `SINGLEPLAYER`, `BBS_SERVER`, `LOCAL_VANILLA_SERVER`) and `ClientSessionApi.getServerStorageKey()`. Subscribe to `ClientSessionChangedEvent` on `BBSMod.events` to react to world joins, BBS handshakes, and disconnects.
- **Client morphs & external transports (`ClientMorphApi`, `RegisterMorphTransportsEvent`, `MorphTransport`)**:
  - `ClientMorphApi.setLocalMorph(player, form)` applies a visual-only morph locally on any client-side `PlayerEntity` without sending network packets.
  - Subscribe to `RegisterMorphTransportsEvent` on `BBSMod.events` to register a `MorphTransport`. When the player is connected to a server without BBS (`LOCAL_VANILLA_SERVER`), BBS invokes `onLocalMorphChanged(uuid, form)` and `onLocalFormTrigger(uuid, triggerId, type)` instead of sending unregistered `bbs:*` packets to the server.

For server-side plugins (Paper, Spigot, Velocity) that do not run on Fabric, see [PROTOCOL.md](PROTOCOL.md) for the `bbs:*` `CustomPayload` wire specification.

## Experimental document ownership and delegated scalar edits

These additions are available in the isolated `assemble/document-hooks` development branch for 1.21.1. API version 2 alone does **not** establish that another distribution has these experimental classes. Compile and run against the matching development artifact; they are not a declaration of complete collaborative-editor support.

`FilmManager.claimDocument(id, Supplier<MapType>)` returns a `FilmDocumentOwner`. The supplier must return the canonical document's normal Value serialization and be safe on the calling thread. Publish an immutable copy when the mutable authority belongs to a different thread. Snapshots returned to callers are copies. While claimed, ordinary save/delete/rename calls and overlapping folder mutations are refused, including paths that alias the claimed document. Claimed documents participate in exists/keys/load before the first checkpoint. Loading a claim reads a copy of its current source instead of stale disk data.

The owner capability's `checkpoint()` writes that source via the existing storage codec and atomically replaces the destination. It returns false on failure or if the filesystem cannot perform the atomic move; it does not fall back to a destructive replacement. No caller-provided legacy save can replace the canonical document. `close()` checkpoints before releasing and throws if that fails, retaining ownership for recovery. A retired owner cannot release a newer claim. Claims are tied to the manager's current canonical root; old-world handles cannot checkpoint into a new world. The host must resolve claims before switching roots or tearing down its world. These methods do not promise fsync, a journal or distributed durability.

`FilmRepositoryRequestEvent` is dispatched before network repository mutations. It exposes the authenticated player's UUID, existing `RepositoryOperation`, source and destination. `reject()` is monotonic. This event is not the final storage barrier: manager ownership also protects direct manager calls. SAVE/RENAME/DELETE requests with a nonnegative callback ID now return their boolean result; a delegated request is not an acknowledgement of durable storage.

`root.bindEdits(ValueEditHandler)` returns one `ValueEditBinding` for a root Value. Keyframe-factory-backed setters, Value copy, and ValueChangeUndo data applications delegate before changing the target. A `ValueEditRequest` holds copied before/after data and LOCAL/UNDO/REDO origin; its target is the trusted in-process Value object, not an identity supplied by the network. The host translates it into its own stable protocol identifiers and validates the request. Unsupported handlers leave the target unchanged. `applyConfirmed` applies validated canonical data without local callbacks or another request. All binding access belongs to its creating thread; reentrant requests are refused. Closing is idempotent and cannot detach a replacement binding.

The before/after data may be `null` for native optional Values such as an empty `ValueForm`.
Requests preserve that absent-value representation; `applyConfirmed(target, null)` delegates it to
the native Value and restores the previous nullable data if application fails. Non-null data remains
defensively copied. Handlers must validate whether null is supported by their own target schema.

Film panel undo/redo and data-panel forceSave delegate to an active binding rather than consuming the local undo stack or saving a full client copy. No-op captures do not add local undo entries. `FilmEditorDocumentEvent(panel, previous, current)` reports replacement of a panel's Film instance after fill; hiding a panel does not dispatch it. Disconnect/world lifecycle remains the addon's responsibility.

Coverage is deliberately incomplete: raw `fromData`, structural list mutation and custom Values that bypass these setters are not universally intercepted. An addon must not enable a complete shared editor based only on these hooks. The initial Assemble adapter allows only explicitly mapped ValueString properties; other scalar proposals are refused. UI save-state presentation, durable acknowledgements, structural editing and network session policy remain separate work.

## Executable example and verification

### Native menu and transient-document extensions (1.21.1 beta-4)

`UIDashboard.registerMenu(String id, IKey label, BooleanSupplier visible, Consumer<ContextMenuManager> builder)`
registers an addon-owned menu in the native menubar. IDs are unique within a dashboard. Labels are resolved
through `IKey`; the visibility predicate is reevaluated when the bar resizes or the active panel changes.
The builder populates the existing context-menu system, retaining native dismissal and submenu behavior.
Register after dashboard creation on the client thread. This extension requires the matching beta-4 core;
Addon API version 2 by itself does not imply its availability.

`UIDataDashboardPanel.openTransientDocument(T document)` opens an in-memory document in its own native tab.
The exact same object reuses its tab. Other tabs remain intact. The transient tab does not load/save its
identity through the server repository or add it to the recent-project trail. A live edit binding still
receives save requests. Picking a repository document clears the transient binding; closing the last tab
clears its reference. An outstanding repository load cannot replace a newer transient document.
The addon remains responsible for session membership, draft recovery and edit-binding lifecycle.

The Assemble document owner publishes copied immutable snapshots for its `claimDocument` supplier.
Repository reads may execute on a different thread from the mutable authority. Such suppliers must be
safe on the calling thread; publication does not permit direct cross-thread mutation or calls to the
authority's guarded `fullSnapshot()`. Returned copies never expose the published map to mutation.


See the reusable [addon template](../tools/templates/addon/README.md). It registers a model form and its own property, a camera clip/editor, a form panel, a form section, a JAR model/resource, translations and two related replay tracks.

```powershell
./gradlew build
tools/target/release/bbs-tools build-addon-example --verify
```

The resulting **named development JAR** is `build/addon-example/bbs-example-verify-dev.jar`. It is not a remapped distribution artifact. Include it in the Fabric development launch with `-Dfabric.addMods=<absolute jar path>`. Set `-Dbbs.example.reportDir=<absolute results directory>` to store common/client test results. Verification entrypoints are included only with `--verify`. A production addon must use its own Loom/remap workflow before distribution.

The checks cover registry regressions, event behavior, property migration, bodyparts, opaque data, capture/application, replay persistence, JAR resources/models and UI registrations. Run a dedicated-server launch with the same fixture to verify common-side separation. Render compatibility additionally needs testing with and without the supported shader configuration when changing rendering.

## NeoForge through Connector on Minecraft 1.21.1

The primary host build remains Fabric. The declared runtime minimum is Fabric Loader 0.16.0; the development loader pin may be newer. The host uses public loader APIs available at that minimum so Connector's Forgified Fabric Loader can resolve its metadata.

Sound hooks in `ServerWorldMixin` use complete method descriptors: Yarn's `playSound` and `playSoundFromEntity` become overloads with the same Mojang name under Connector. A bare method name incorrectly targets both signatures. Interception of block interactions, audio initialization and mob features uses `WrapOperation`, with calls forwarded through `Operation.call`. This also avoids Connector's conversion of a Redirect's single `at` annotation into a list rejected by MixinExtras' factory redirect transformer.

Keep these descriptor and operation contracts intact when changing the hooks. Compile-time validation does not replace in-game checks of action recording, loopback audio capture, mob features and shaders.

Validation on 2026-10-13: the host and Photon addon builds passed. NeoForge 21.1.248 with Connector beta.12 loaded Photon's COMMON and CLIENT API-2 entrypoints and reached the client title screen. Nine runtime registration/resource/persistence checks passed. A dedicated server loaded only the COMMON entrypoint, generated its development world and reached `Done`. Both launches shut down cleanly. Shader-enabled FX playback, recording, loopback audio and mob-feature visual behavior remain pending manual review.

## Validation snapshot (2026-10-04)

The BBS build passed. The independent development addon passed 29 common checks in the classic client, 13 client UI/resource/model checks, and 29 common checks in a fresh dedicated-server process without BBS client output. Imports and translation parity passed. The dedicated server stopped at the EULA gate before opening a world; this verifies initialization, not an end-to-end multiplayer session. Shader-enabled visual verification was not performed for this API change.

Bound Film roots also suppress the ordinary Film lifecycle action-state packets and delayed replay-data synchronization. Their provider owns publication and runtime coordination; private editing copies must not enter the legacy server Film loader.
